package io.github.lucateam_wt.tumbler.ui.lock

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso
import io.github.lucateam_wt.tumbler.R
import io.github.lucateam_wt.tumbler.lock.AppLock
import io.github.lucateam_wt.tumbler.lock.AuthPurpose
import io.github.lucateam_wt.tumbler.lock.AuthResult
import io.github.lucateam_wt.tumbler.settings.LockTimeout
import io.github.lucateam_wt.tumbler.settings.SharedPreferencesSettingsRepository
import io.github.lucateam_wt.tumbler.ui.accounts.AccountItem
import io.github.lucateam_wt.tumbler.ui.accounts.AccountListScreen
import io.github.lucateam_wt.tumbler.ui.accounts.AccountListUiState
import io.github.lucateam_wt.tumbler.ui.accounts.MigrationProgress
import io.github.lucateam_wt.tumbler.ui.accounts.StorageNotice
import io.github.lucateam_wt.tumbler.ui.accounts.StorageNoticeKind
import io.github.lucateam_wt.tumbler.ui.accounts.StorageTags
import io.github.lucateam_wt.tumbler.ui.assertTextsFit
import io.github.lucateam_wt.tumbler.ui.navigation.DrawerTags
import io.github.lucateam_wt.tumbler.ui.theme.TumblerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The lock gate with the real [AppLock] and a fake prompt: what is composed while locked, the
 * automatic prompt, unlock, cancel, failure, the paused state, Back, a timed-out return, the
 * storage states under the lock, TalkBack roles and font scale 1.3.
 */
class LockScreenTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int) = composeRule.activity.getString(id)

    private lateinit var settings: SharedPreferencesSettingsRepository
    private val authenticator = FakeAppAuthenticator()
    private var now = 10_000_000L
    private var leaves = 0

    private val issuer = "Example Corp"
    private val accountName = "alice@example.com"
    private val code = "731942"

    private val loaded = AccountListUiState(
        isLoading = false,
        accounts = listOf(
            AccountItem.TotpItem(id = "t1", issuer = issuer, accountName = accountName, code = code, secondsRemaining = 20, period = 30),
        ),
    )

    /** What the list shows; tests may change it. */
    private var listState by mutableStateOf(loaded)

    @Before
    fun setUp() {
        settings = testSettings()
    }

    @After
    fun tearDown() {
        deleteTestSettings()
    }

    /** A cold start: the lock as stored in [settings], the gate over the accounts list. */
    private fun coldStart(lockOn: Boolean = true, timeout: LockTimeout = LockTimeout.MINUTE_1, fontScale: Float = 1f): AppLock {
        settings.setAppLockEnabled(lockOn)
        settings.setLockTimeout(timeout)
        val lock = startedLock(settings, authenticator) { now }
        composeRule.setContent {
            TumblerTheme(dynamicColor = false) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    val state by lock.state.collectAsState()
                    AppLockGate(state = state, lock = lock, onLeave = { leaves++ }) {
                        AccountListScreen(
                            state = listState,
                            onAddClick = {},
                            onCopyCode = {},
                            onNextHotpCode = {},
                            onDelete = {},
                            onActionFailureShown = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        return lock
    }

    private fun tag(tag: String) = composeRule.onNodeWithTag(tag)

    private fun assertAccountAbsent() {
        composeRule.assertNoNodeMentions(issuer, accountName, code, "731 942")
    }

    private fun assertAccountShown() {
        composeRule.onNode(hasText(accountName, substring = true), useUnmergedTree = true).assertExists()
    }

    @Test
    fun coldStartShowsOnlyTheLockScreenAndPromptsOnce() {
        coldStart()

        tag(LockTags.SCREEN).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.lock_title)).assertIsDisplayed()
        assertAccountAbsent()
        assertEquals(listOf(AuthPurpose.UNLOCK), authenticator.prompts)
    }

    @Test
    fun theAbsenceCheckFindsTheAccountOnceUnlocked() {
        // Control: the check that proves absence does see the row when it is there.
        coldStart(lockOn = false)

        assertAccountShown()
        var failed = false
        try {
            assertAccountAbsent()
        } catch (_: AssertionError) {
            failed = true
        }
        assertTrue("assertNoNodeMentions must find the row", failed)
    }

    @Test
    fun aSuccessfulPromptRevealsTheList() {
        coldStart()

        authenticator.complete(AuthResult.SUCCESS)

        composeRule.waitForIdle()
        tag(LockTags.SCREEN).assertDoesNotExist()
        assertAccountShown()
    }

    @Test
    fun aCancelledPromptKeepsTheAppLockedAndUnlockPromptsAgain() {
        coldStart()

        authenticator.complete(AuthResult.CANCELLED)
        composeRule.waitForIdle()

        tag(LockTags.SCREEN).assertIsDisplayed()
        assertAccountAbsent()
        assertEquals("no second automatic prompt", 1, authenticator.prompts.size)

        tag(LockTags.UNLOCK).performClick()
        assertEquals(listOf(AuthPurpose.UNLOCK, AuthPurpose.UNLOCK), authenticator.prompts)
        authenticator.complete(AuthResult.SUCCESS)
        composeRule.waitForIdle()
        assertAccountShown()
    }

    @Test
    fun aFailedPromptSaysSoAndStaysLocked() {
        coldStart()

        authenticator.complete(AuthResult.FAILED)
        composeRule.waitForIdle()

        tag(LockTags.FAILED).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.lock_failed)).assertIsDisplayed()
        assertAccountAbsent()
    }

    @Test
    fun withoutAScreenLockTheLockIsPausedAndOpensWithoutAPrompt() {
        authenticator.available = false
        coldStart()

        tag(LockTags.PAUSED).assertIsDisplayed()
        tag(LockTags.UNLOCK).assertDoesNotExist()
        assertAccountAbsent()
        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)

        tag(LockTags.OPEN_PAUSED).performClick()

        composeRule.waitForIdle()
        assertAccountShown()
        assertTrue("the setting stays on", settings.appLockEnabled.value)
    }

    @Test
    fun backOnTheLockScreenLeavesWithoutRevealingTheApp() {
        coldStart()

        Espresso.pressBack()

        composeRule.waitForIdle()
        assertEquals(1, leaves)
        tag(LockTags.SCREEN).assertIsDisplayed()
        assertAccountAbsent()
    }

    @Test
    fun aReturnAfterTheTimeoutLocksAgainAndPrompts() {
        val lock = coldStart(timeout = LockTimeout.SECONDS_30)
        authenticator.complete(AuthResult.SUCCESS)
        composeRule.waitForIdle()
        assertAccountShown()

        composeRule.runOnUiThread {
            lock.onBackground()
            now += 29_999
            lock.onForeground()
        }
        composeRule.waitForIdle()
        assertAccountShown()

        composeRule.runOnUiThread {
            lock.onBackground()
            now += 30_000
            lock.onForeground()
        }
        composeRule.waitForIdle()

        tag(LockTags.SCREEN).assertIsDisplayed()
        assertAccountAbsent()
        assertEquals(listOf(AuthPurpose.UNLOCK, AuthPurpose.UNLOCK), authenticator.prompts)
    }

    @Test
    fun theMigrationProgressStaysUnderTheLockAndShowsAfterUnlock() {
        listState = AccountListUiState(isLoading = true, migration = MigrationProgress(done = 3, total = 8))
        coldStart()

        tag(StorageTags.MIGRATION).assertDoesNotExist()
        tag(LockTags.SCREEN).assertIsDisplayed()

        authenticator.complete(AuthResult.SUCCESS)
        composeRule.waitForIdle()

        tag(StorageTags.MIGRATION).assertIsDisplayed()
        // drawerAccess is unchanged: no menu button while the migration runs.
        tag(DrawerTags.OPEN_BUTTON).assertDoesNotExist()
    }

    @Test
    fun theNewStorageKeyBannerStaysUnderTheLockAndShowsAfterUnlock() {
        listState = loaded.copy(storageNotice = StorageNotice(StorageNoticeKind.NEW_KEY_REQUIRED, unreadableCount = 1))
        coldStart()

        tag(StorageTags.BANNER).assertDoesNotExist()
        assertAccountAbsent()

        authenticator.complete(AuthResult.SUCCESS)
        composeRule.waitForIdle()

        tag(StorageTags.BANNER).assertIsDisplayed()
        tag(DrawerTags.OPEN_BUTTON).assertIsDisplayed()
    }

    @Test
    fun theLockScreenReadsAsHeadingAndButtonForTalkBack() {
        coldStart()

        composeRule.onNodeWithText(string(R.string.lock_title))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        tag(LockTags.UNLOCK)
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(hasText(string(R.string.lock_unlock)))
    }

    @Test
    fun nothingIsClippedAtFontScale13() {
        coldStart(fontScale = 1.3f)
        authenticator.complete(AuthResult.FAILED)
        composeRule.waitForIdle()

        assertTextsFit(
            composeRule.onNodeWithText(string(R.string.lock_title), useUnmergedTree = true),
            composeRule.onNodeWithText(string(R.string.lock_failed), useUnmergedTree = true),
            composeRule.onNodeWithText(string(R.string.lock_unlock), useUnmergedTree = true),
        )
    }

    @Test
    fun thePausedNoticeFitsAtFontScale13() {
        authenticator.available = false
        coldStart(fontScale = 1.3f)

        assertTextsFit(
            composeRule.onNodeWithText(string(R.string.lock_title), useUnmergedTree = true),
            composeRule.onNodeWithText(string(R.string.lock_paused_message), useUnmergedTree = true),
            composeRule.onNodeWithText(string(R.string.lock_open_paused), useUnmergedTree = true),
        )
    }
}
