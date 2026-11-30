package io.github.lucateam_wt.tumbler.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import io.github.lucateam_wt.tumbler.R
import io.github.lucateam_wt.tumbler.lock.AppLock
import io.github.lucateam_wt.tumbler.lock.AuthPurpose
import io.github.lucateam_wt.tumbler.lock.AuthResult
import io.github.lucateam_wt.tumbler.settings.LockTimeout
import io.github.lucateam_wt.tumbler.settings.SharedPreferencesSettingsRepository
import io.github.lucateam_wt.tumbler.settings.ThemeMode
import io.github.lucateam_wt.tumbler.ui.assertTextsFit
import io.github.lucateam_wt.tumbler.ui.lock.FakeAppAuthenticator
import io.github.lucateam_wt.tumbler.ui.lock.deleteTestSettings
import io.github.lucateam_wt.tumbler.ui.lock.startedLock
import io.github.lucateam_wt.tumbler.ui.lock.testSettings
import io.github.lucateam_wt.tumbler.ui.theme.TumblerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The Security section of Settings, wired like the app (the real [AppLock] over a test settings
 * file, a fake prompt): turning the lock on or off needs a successful prompt (off needs none
 * while paused), the unavailable and paused states, "Lock after", the two other switches, TalkBack roles and font scale 1.3.
 */
class SecuritySettingsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int) = composeRule.activity.getString(id)

    private lateinit var settings: SharedPreferencesSettingsRepository
    private val authenticator = FakeAppAuthenticator()
    private lateinit var lock: AppLock

    @Before
    fun setUp() {
        settings = testSettings()
    }

    @After
    fun tearDown() {
        deleteTestSettings()
    }

    /** Settings as the app shows it; the lock gate is not part of this test, so its state does not matter. */
    private fun show(lockOn: Boolean = false, fontScale: Float = 1f) {
        settings.setAppLockEnabled(lockOn)
        lock = startedLock(settings, authenticator) { 0L }
        val actions = SecuritySettingsActions(
            onAppLockChange = { on -> if (on) lock.turnOn() else lock.turnOff() },
            onLockTimeoutChange = settings::setLockTimeout,
            onBlockScreenshotsChange = settings::setBlockScreenshots,
            onClearCopiedCodesChange = settings::setClearCopiedCodes,
        )
        composeRule.setContent {
            TumblerTheme(dynamicColor = false) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                    SettingsScreen(
                        themeMode = ThemeMode.SYSTEM,
                        onThemeModeChange = {},
                        onBack = {},
                        security = SecuritySettings(
                            appLockEnabled = settings.appLockEnabled.collectAsState().value,
                            authenticationAvailable = lock.authenticationAvailable.collectAsState().value,
                            lockTimeout = settings.lockTimeout.collectAsState().value,
                            blockScreenshots = settings.blockScreenshots.collectAsState().value,
                            clearCopiedCodes = settings.clearCopiedCodes.collectAsState().value,
                        ),
                        securityActions = actions,
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    /**
     * A node by its tag in the merged tree, the nodes TalkBack focuses. Only for tags on a whole
     * row (a merging `toggleable` / `selectable`) or on a node that merges nothing: a tag inside
     * a merging row is not in the merged tree (a merged node keeps its own tag, not its
     * children's).
     */
    private fun tag(tag: String) = composeRule.onNodeWithTag(tag).performScrollTo()

    /**
     * The app lock row explains [summary]: TalkBack's node for the row (one merged switch) holds
     * the title and that text, and the summary line itself (tagged inside the row, so found in
     * the unmerged tree) shows it.
     */
    private fun assertAppLockRowExplains(summary: Int) {
        val text = string(summary)
        tag(SettingsTags.APP_LOCK)
            .assert(hasText(string(R.string.settings_app_lock)))
            .assert(hasText(text))
        composeRule.onNodeWithTag(SettingsTags.APP_LOCK_SUMMARY, useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assert(hasText(text))
    }

    @Test
    fun theSectionHasAHeadingAndTheDefaults() {
        show()

        composeRule.onNodeWithText(string(R.string.settings_security))
            .performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        tag(SettingsTags.APP_LOCK).assertIsOff().assertIsEnabled()
        tag(SettingsTags.BLOCK_SCREENSHOTS).assertIsOn()
        tag(SettingsTags.CLEAR_COPIED_CODES).assertIsOn()
        tag(SettingsTags.lockAfterOption(LockTimeout.MINUTE_1)).assertIsSelected()
        for (switch in listOf(SettingsTags.APP_LOCK, SettingsTags.BLOCK_SCREENSHOTS, SettingsTags.CLEAR_COPIED_CODES)) {
            tag(switch)
                .assertHasClickAction()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        }
        tag(SettingsTags.LOCK_AFTER_GROUP).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
    }

    @Test
    fun turningTheLockOnNeedsASuccessfulPrompt() {
        show()

        tag(SettingsTags.APP_LOCK).performClick()

        assertEquals(listOf(AuthPurpose.TURN_ON), authenticator.prompts)
        tag(SettingsTags.APP_LOCK).assertIsOff()
        assertFalse(settings.appLockEnabled.value)

        authenticator.complete(AuthResult.SUCCESS)
        composeRule.waitForIdle()

        tag(SettingsTags.APP_LOCK).assertIsOn()
        assertTrue(settings.appLockEnabled.value)
    }

    @Test
    fun aCancelledPromptLeavesTheLockOff() {
        show()

        tag(SettingsTags.APP_LOCK).performClick()
        authenticator.complete(AuthResult.CANCELLED)
        composeRule.waitForIdle()

        tag(SettingsTags.APP_LOCK).assertIsOff()
        assertFalse(settings.appLockEnabled.value)
    }

    @Test
    fun turningTheLockOffNeedsASuccessfulPrompt() {
        show(lockOn = true)

        tag(SettingsTags.APP_LOCK).assertIsOn().performClick()

        assertEquals(listOf(AuthPurpose.TURN_OFF), authenticator.prompts)
        tag(SettingsTags.APP_LOCK).assertIsOn()
        assertTrue(settings.appLockEnabled.value)

        authenticator.complete(AuthResult.SUCCESS)
        composeRule.waitForIdle()

        tag(SettingsTags.APP_LOCK).assertIsOff()
        assertFalse(settings.appLockEnabled.value)
    }

    @Test
    fun aCancelledOrFailedTurnOffPromptLeavesTheLockOn() {
        show(lockOn = true)

        for (result in listOf(AuthResult.CANCELLED, AuthResult.FAILED)) {
            tag(SettingsTags.APP_LOCK).performClick()
            authenticator.complete(result)
            composeRule.waitForIdle()

            tag(SettingsTags.APP_LOCK).assertIsOn()
            assertTrue(result.name, settings.appLockEnabled.value)
        }
        assertEquals(listOf(AuthPurpose.TURN_OFF, AuthPurpose.TURN_OFF), authenticator.prompts)
        tag(SettingsTags.lockAfterOption(LockTimeout.MINUTE_1)).assertIsEnabled()
    }

    @Test
    fun withoutAScreenLockTheSwitchIsDisabledAndSaysWhy() {
        authenticator.available = false
        show()

        tag(SettingsTags.APP_LOCK).assertIsOff().assertIsNotEnabled()
        assertAppLockRowExplains(R.string.settings_app_lock_unavailable)
        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)
    }

    @Test
    fun aLockThatIsOnWithoutAScreenLockShowsThePausedNoticeAndTurnsOffWithoutAPrompt() {
        authenticator.available = false
        show(lockOn = true)

        assertAppLockRowExplains(R.string.settings_app_lock_paused)
        tag(SettingsTags.APP_LOCK).assertIsOn().assertIsEnabled().performClick()

        tag(SettingsTags.APP_LOCK).assertIsOff()
        assertFalse(settings.appLockEnabled.value)
        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)
    }

    @Test
    fun lockAfterIsOneRadioGroupEnabledOnlyWhileTheLockIsOn() {
        show()
        for (timeout in LockTimeout.entries) {
            tag(SettingsTags.lockAfterOption(timeout))
                .assertIsNotEnabled()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        }

        tag(SettingsTags.APP_LOCK).performClick()
        authenticator.complete(AuthResult.SUCCESS)
        composeRule.waitForIdle()
        tag(SettingsTags.lockAfterOption(LockTimeout.IMMEDIATELY)).assertIsEnabled().performClick()

        tag(SettingsTags.lockAfterOption(LockTimeout.IMMEDIATELY)).assertIsSelected()
        tag(SettingsTags.lockAfterOption(LockTimeout.MINUTE_1)).assertIsNotSelected()
        assertEquals(LockTimeout.IMMEDIATELY, settings.lockTimeout.value)
    }

    @Test
    fun theScreenshotAndClipboardSwitchesSaveTheirValue() {
        show()

        tag(SettingsTags.BLOCK_SCREENSHOTS).performClick()
        tag(SettingsTags.CLEAR_COPIED_CODES).performClick()

        tag(SettingsTags.BLOCK_SCREENSHOTS).assertIsOff()
        tag(SettingsTags.CLEAR_COPIED_CODES).assertIsOff()
        assertFalse(settings.blockScreenshots.value)
        assertFalse(settings.clearCopiedCodes.value)
    }

    @Test
    fun nothingIsClippedAtFontScale13() {
        show(fontScale = 1.3f)

        val texts = listOf(
            R.string.settings_security,
            R.string.settings_app_lock,
            R.string.settings_app_lock_summary,
            R.string.settings_lock_after,
            R.string.settings_lock_after_immediately,
            R.string.settings_lock_after_30s,
            R.string.settings_lock_after_1m,
            R.string.settings_lock_after_5m,
            R.string.settings_block_screenshots,
            R.string.settings_block_screenshots_summary,
            R.string.settings_clear_copied_codes,
            R.string.settings_clear_copied_codes_summary,
        ).map { composeRule.onNodeWithText(string(it), useUnmergedTree = true) }
        assertTextsFit(*texts.toTypedArray())
    }

    @Test
    fun thePausedNoticeFitsAtFontScale13() {
        authenticator.available = false
        show(lockOn = true, fontScale = 1.3f)

        assertTextsFit(composeRule.onNodeWithText(string(R.string.settings_app_lock_paused), useUnmergedTree = true))
    }
}
