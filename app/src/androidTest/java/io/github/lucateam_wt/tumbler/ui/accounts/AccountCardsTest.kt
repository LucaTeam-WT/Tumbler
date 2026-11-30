package io.github.lucateam_wt.tumbler.ui.accounts

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.then
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.lucateam_wt.tumbler.R
import io.github.lucateam_wt.tumbler.ui.assertTextsFit
import io.github.lucateam_wt.tumbler.ui.lock.AppLockGate
import io.github.lucateam_wt.tumbler.ui.lock.FakeAppAuthenticator
import io.github.lucateam_wt.tumbler.ui.lock.LockTags
import io.github.lucateam_wt.tumbler.ui.lock.assertNoNodeMentions
import io.github.lucateam_wt.tumbler.ui.lock.deleteTestSettings
import io.github.lucateam_wt.tumbler.ui.lock.startedLock
import io.github.lucateam_wt.tumbler.ui.lock.testSettings
import io.github.lucateam_wt.tumbler.ui.theme.TumblerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The refreshed accounts list: card content, the single TalkBack description, decorative ring,
 * separate buttons, long press, search, the no-match and empty states, the adaptive grid, font
 * scale 1.3 (English and Vietnamese) and the lock gate. Public test values only.
 */
class AccountCardsTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** Resources in the language the content is shown in (see [show]). */
    private var resourcesContext: Context? = null

    private fun context(): Context = resourcesContext ?: composeRule.activity

    private fun string(id: Int, vararg args: Any) = context().getString(id, *args)

    private fun secondsLeft(seconds: Int) =
        context().resources.getQuantityString(R.plurals.account_seconds_remaining, seconds, seconds)

    private val github = AccountItem.TotpItem(
        id = "t1",
        issuer = "GitHub",
        accountName = "alice@example.com",
        code = "123456",
        secondsRemaining = 4,
        period = 30,
        nextCode = "654321",
    )
    private val mail = AccountItem.HotpItem(id = "h1", issuer = "Example Mail", accountName = "bob", code = "755224")
    private val bank = AccountItem.TotpItem(
        id = "t2",
        issuer = "Bank",
        accountName = "carol",
        code = "12345678",
        secondsRemaining = 20,
        period = 30,
    )
    private val noIssuer = AccountItem.TotpItem(
        id = "t3",
        issuer = "",
        accountName = "dana@example.com",
        code = "111222",
        secondsRemaining = 15,
        period = 30,
    )

    private fun stateOf(vararg items: AccountItem) = AccountListUiState(isLoading = false, accounts = items.toList())

    @After
    fun tearDown() {
        deleteTestSettings()
    }

    private fun show(
        state: AccountListUiState,
        onCopyCode: (String) -> Unit = {},
        size: DpSize? = null,
        fontScale: Float? = null,
        vietnamese: Boolean = false,
    ) {
        var override: DeviceConfigurationOverride? = null
        fun add(next: DeviceConfigurationOverride) {
            override = override?.then(next) ?: next
        }
        size?.let { add(DeviceConfigurationOverride.ForcedSize(it)) }
        fontScale?.let { add(DeviceConfigurationOverride.FontScale(it)) }
        if (vietnamese) add(DeviceConfigurationOverride.Locales(LocaleList("vi")))
        composeRule.setContent {
            val content = @androidx.compose.runtime.Composable {
                // Expected strings come from the same (maybe Vietnamese) resources as the screen.
                resourcesContext = LocalContext.current
                TumblerTheme(dynamicColor = false) {
                    AccountListScreen(
                        state = state,
                        onAddClick = {},
                        onCopyCode = onCopyCode,
                        onNextHotpCode = {},
                        onDelete = {},
                        onActionFailureShown = {},
                    )
                }
            }
            val chosen = override
            if (chosen == null) content() else DeviceConfigurationOverride(chosen) { content() }
        }
        composeRule.waitForIdle()
    }

    private fun row(item: AccountItem) = composeRule.onNodeWithTag(AccountListTags.row(item.id))

    private fun tag(tag: String) = composeRule.onNodeWithTag(tag)

    private fun unmergedText(text: String) = composeRule.onNodeWithText(text, useUnmergedTree = true)

    private fun SemanticsNodeInteraction.description(): List<String>? =
        fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)

    // --- Card content ---

    @Test
    fun cardShowsAvatarIssuerAccountGroupedCodeAndNextCode() {
        show(stateOf(github))

        unmergedText("G").assertIsDisplayed()
        unmergedText("GitHub").assertIsDisplayed()
        unmergedText("alice@example.com").assertIsDisplayed()
        unmergedText("123 456").assertIsDisplayed()
        composeRule.onNodeWithTag(AccountListTags.NEXT_CODE, useUnmergedTree = true).assertIsDisplayed()
        unmergedText("654 321").assertIsDisplayed()
        unmergedText(string(R.string.account_next_label)).assertIsDisplayed()
        composeRule.onNodeWithTag(AccountListTags.RING, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun eightDigitCodesAreGroupedFourAndFour() {
        show(stateOf(bank))

        row(bank).assertIsDisplayed()
        unmergedText("1234 5678").assertIsDisplayed()
    }

    @Test
    fun accountWithoutIssuerUsesTheAccountNameForAvatarAndTitle() {
        show(stateOf(noIssuer))

        unmergedText("D").assertIsDisplayed()
        unmergedText("dana@example.com").assertIsDisplayed()
    }

    @Test
    fun hotpCardHasANextCodeButtonAndNoCountdown() {
        show(stateOf(mail, bank))

        tag(AccountListTags.hotpButton(mail.id)).assertIsDisplayed().assertHasClickAction()
        // One ring, for the TOTP card only.
        assertEquals(1, composeRule.onAllNodesWithTag(AccountListTags.RING, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    // --- TalkBack semantics ---

    @Test
    fun cardIsOneMergedNodeWithOneSpokenDescription() {
        show(stateOf(github, mail))

        val totpExpected = listOf(
            string(R.string.account_card_name, "GitHub", "alice@example.com"),
            string(R.string.account_card_code, "1 2 3 4 5 6"),
            string(R.string.account_next_totp_code_description, "6 5 4 3 2 1"),
            secondsLeft(4),
        ).joinToString(", ")
        assertEquals(listOf(totpExpected), row(github).description())

        val hotpExpected = listOf(
            string(R.string.account_card_name, "Example Mail", "bob"),
            string(R.string.account_card_code, "7 5 5 2 2 4"),
        ).joinToString(", ")
        assertEquals(listOf(hotpExpected), row(mail).description())
    }

    @Test
    fun textsInsideTheCardAreHiddenFromAccessibilityServices() {
        show(stateOf(github))

        for (text in listOf("G", "GitHub", "alice@example.com", "123 456", "654 321")) {
            val config = unmergedText(text).fetchSemanticsNode().config
            assertTrue("$text is not hidden", SemanticsProperties.HideFromAccessibility in config)
        }
    }

    @Test
    fun ringIsDecorativeAndNothingOnTheCardIsALiveRegion() {
        show(stateOf(github))

        val ring = composeRule.onNodeWithTag(AccountListTags.RING, useUnmergedTree = true).fetchSemanticsNode().config
        assertNull(ring.getOrNull(SemanticsProperties.ContentDescription))
        assertNull(ring.getOrNull(SemanticsProperties.ProgressBarRangeInfo))
        val liveRegions = composeRule.onAllNodes(
            SemanticsMatcher("is a live region") { SemanticsProperties.LiveRegion in it.config },
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue("live regions: $liveRegions", liveRegions.isEmpty())
    }

    @Test
    fun theDescriptionFollowsTheSecondsWithoutALiveRegion() {
        composeRule.mainClock.autoAdvance = false
        val state = androidx.compose.runtime.mutableStateOf(stateOf(bank))
        composeRule.setContent {
            TumblerTheme(dynamicColor = false) {
                AccountListScreen(state.value, {}, {}, {}, {}, {})
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue(row(bank).description().orEmpty().single().endsWith(secondsLeft(20)))

        state.value = stateOf(bank.copy(secondsRemaining = 19))
        composeRule.mainClock.advanceTimeBy(500)

        assertTrue(row(bank).description().orEmpty().single().endsWith(secondsLeft(19)))
        assertNull(row(bank).fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion))
    }

    @Test
    fun menuAndHotpButtonsAreSeparateNodesThatNameTheAccount() {
        show(stateOf(github, mail))

        tag(AccountListTags.menuButton(github.id)).assertHasClickAction()
        assertEquals(
            listOf(string(R.string.action_more_options_for, "GitHub (alice@example.com)")),
            tag(AccountListTags.menuButton(github.id)).description(),
        )
        assertEquals(
            listOf(string(R.string.action_next_code_for, "Example Mail (bob)")),
            tag(AccountListTags.hotpButton(mail.id)).description(),
        )
        // Neither button is merged into the card's own node.
        val cardText = row(mail).description().orEmpty().joinToString()
        assertTrue(cardText, string(R.string.action_more_options_for, "Example Mail (bob)") !in cardText)
        assertTrue(cardText, string(R.string.action_next_code_for, "Example Mail (bob)") !in cardText)
    }

    @Test
    fun cardOffersCopyAsItsClickLabel() {
        show(stateOf(github))

        val click = row(github).fetchSemanticsNode().config[SemanticsActions.OnClick]
        assertEquals(string(R.string.action_copy_code), click.label)
    }

    // --- Interaction ---

    @Test
    fun longPressDoesNothing() {
        val copied = mutableListOf<String>()
        show(stateOf(github), onCopyCode = { copied += it })

        row(github).performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertTrue(copied.isEmpty())
        tag(AccountListTags.MENU_COPY).assertDoesNotExist()
        tag(AccountListTags.MENU_DELETE).assertDoesNotExist()
    }

    @Test
    fun tapCopiesTheCurrentCodeAndShowsFeedback() {
        val copied = mutableListOf<String>()
        show(stateOf(github), onCopyCode = { copied += it })

        row(github).performClick()

        assertEquals(listOf("123456"), copied)
        composeRule.onNodeWithText(string(R.string.account_code_copied)).assertIsDisplayed()
    }

    // --- Search ---

    private fun openSearch() {
        tag(AccountListTags.SEARCH_BUTTON).performClick()
        tag(AccountListTags.SEARCH_FIELD).assertIsDisplayed()
    }

    private fun assertRows(shown: List<AccountItem>, hidden: List<AccountItem>) {
        shown.forEach { row(it).assertExists() }
        hidden.forEach { row(it).assertDoesNotExist() }
    }

    @Test
    fun searchNarrowsByIssuerAndAccountNameIgnoringCaseAndClears() {
        show(stateOf(github, mail, bank))
        openSearch()

        tag(AccountListTags.SEARCH_FIELD).performTextInput("git")
        assertRows(shown = listOf(github), hidden = listOf(mail, bank))

        tag(AccountListTags.SEARCH_FIELD).performTextReplacement("BOB")
        assertRows(shown = listOf(mail), hidden = listOf(github, bank))

        tag(AccountListTags.SEARCH_CLEAR).performClick()
        assertRows(shown = listOf(github, mail, bank), hidden = emptyList())
        tag(AccountListTags.SEARCH_FIELD).assertIsDisplayed()
    }

    @Test
    fun closingSearchClearsTheQuery() {
        show(stateOf(github, mail, bank))
        openSearch()
        tag(AccountListTags.SEARCH_FIELD).performTextInput("bank")
        assertRows(shown = listOf(bank), hidden = listOf(github, mail))

        tag(AccountListTags.SEARCH_CLOSE).performClick()

        tag(AccountListTags.SEARCH_FIELD).assertDoesNotExist()
        assertRows(shown = listOf(github, mail, bank), hidden = emptyList())
        openSearch()
        composeRule.onNode(hasTestTag(AccountListTags.SEARCH_FIELD)).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("")),
        )
    }

    @Test
    fun backClosesSearchAndClearsTheQuery() {
        show(stateOf(github, mail))
        openSearch()
        tag(AccountListTags.SEARCH_FIELD).performTextInput("mail")
        assertRows(shown = listOf(mail), hidden = listOf(github))

        // The dispatcher directly: a real Back would first only hide the keyboard.
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        tag(AccountListTags.SEARCH_FIELD).assertDoesNotExist()
        assertRows(shown = listOf(github, mail), hidden = emptyList())
    }

    @Test
    fun noMatchStateIsShownAndAnnouncedOnce() {
        show(stateOf(github, mail))
        openSearch()

        tag(AccountListTags.SEARCH_FIELD).performTextInput("zzz")

        tag(AccountListTags.NO_MATCHES).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.accounts_no_matches_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.accounts_no_matches_body)).assertIsDisplayed()
        assertRows(shown = emptyList(), hidden = listOf(github, mail))
        val title = composeRule.onNodeWithText(string(R.string.accounts_no_matches_title)).fetchSemanticsNode().config
        assertEquals(LiveRegionMode.Polite, title[SemanticsProperties.LiveRegion])
        assertTrue(SemanticsProperties.Heading in title)
    }

    @Test
    fun searchIsNotOfferedWithoutAccounts() {
        show(AccountListUiState(isLoading = false))

        tag(AccountListTags.SEARCH_BUTTON).assertDoesNotExist()
        tag(AccountListTags.EMPTY).assertIsDisplayed()
    }

    @Test
    fun emptyStateKeepsTheAddButtonAsItsOneCallToAction() {
        show(AccountListUiState(isLoading = false))

        tag(AccountListTags.EMPTY).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.accounts_empty_title)).assertIsDisplayed()
        tag(AccountListTags.ADD_BUTTON).assertIsDisplayed().assertHasClickAction()
        val clickableInEmptyState = composeRule.onAllNodes(
            hasClickAction() and hasAnyAncestor(hasTestTag(AccountListTags.EMPTY)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertTrue(clickableInEmptyState.isEmpty())
    }

    // --- Adaptive layout ---

    private fun bounds(item: AccountItem) = row(item).fetchSemanticsNode().boundsInRoot

    @Test
    fun wideScreenShowsCardsSideBySide() {
        show(stateOf(github, mail, bank, noIssuer), size = DpSize(900.dp, 700.dp))

        val first = bounds(github)
        val second = bounds(mail)
        assertEquals(first.top, second.top, 1f)
        assertTrue("second column starts after the first", second.left > first.right)
    }

    @Test
    fun phoneWidthShowsOneColumn() {
        show(stateOf(github, mail), size = DpSize(360.dp, 740.dp))

        val first = bounds(github)
        val second = bounds(mail)
        assertEquals(first.left, second.left, 1f)
        assertTrue("second card is below the first", second.top >= first.bottom)
    }

    // --- Font scale 1.3 ---

    @Test
    fun cardTextsFitAtFontScale13() {
        show(stateOf(github, mail), fontScale = 1.3f)

        assertTextsFit(
            unmergedText("G"),
            unmergedText("GitHub"),
            unmergedText("alice@example.com"),
            unmergedText("123 456"),
            unmergedText(string(R.string.account_next_label)),
            unmergedText("654 321"),
            unmergedText("E"),
            unmergedText("Example Mail"),
            unmergedText("bob"),
            unmergedText("755 224"),
        )
    }

    @Test
    fun eightDigitCodeFitsAtFontScale13OnAPhone() {
        show(stateOf(bank), size = DpSize(360.dp, 740.dp), fontScale = 1.3f)

        assertTextsFit(unmergedText("Bank"), unmergedText("carol"), unmergedText("1234 5678"))
    }

    @Test
    fun searchAndNoMatchTextsFitAtFontScale13() {
        show(stateOf(github), fontScale = 1.3f)
        openSearch()
        assertTextsFit(unmergedText(string(R.string.accounts_search_hint)))

        tag(AccountListTags.SEARCH_FIELD).performTextInput("zzz")
        assertTextsFit(
            unmergedText(string(R.string.accounts_no_matches_title)),
            unmergedText(string(R.string.accounts_no_matches_body)),
        )
    }

    @Test
    fun vietnameseTextsFitAtFontScale13() {
        show(stateOf(github, mail), fontScale = 1.3f, vietnamese = true)
        // The resources really are Vietnamese.
        assertEquals("Tiếp theo", string(R.string.account_next_label))

        assertTextsFit(unmergedText(string(R.string.account_next_label)), unmergedText("654 321"), unmergedText("755 224"))
        openSearch()
        assertTextsFit(unmergedText(string(R.string.accounts_search_hint)))
        tag(AccountListTags.SEARCH_FIELD).performTextInput("zzz")
        assertTextsFit(
            unmergedText(string(R.string.accounts_no_matches_title)),
            unmergedText(string(R.string.accounts_no_matches_body)),
        )
    }

    @Test
    fun vietnameseEmptyStateFitsAtFontScale13() {
        show(AccountListUiState(isLoading = false), fontScale = 1.3f, vietnamese = true)

        assertTextsFit(
            unmergedText(string(R.string.accounts_empty_title)),
            unmergedText(string(R.string.accounts_empty_body)),
        )
    }

    // --- Lock ---

    @Test
    fun whileLockedNoCardContentIsComposed() {
        val settings = testSettings()
        settings.setAppLockEnabled(true)
        val authenticator = FakeAppAuthenticator()
        val lock = startedLock(settings, authenticator) { 10_000_000L }
        composeRule.setContent {
            TumblerTheme(dynamicColor = false) {
                val lockState by lock.state.collectAsState()
                AppLockGate(state = lockState, lock = lock, onLeave = {}) {
                    AccountListScreen(stateOf(github, mail), {}, {}, {}, {}, {})
                }
            }
        }
        composeRule.waitForIdle()

        tag(LockTags.SCREEN).assertIsDisplayed()
        row(github).assertDoesNotExist()
        tag(AccountListTags.menuButton(github.id)).assertDoesNotExist()
        tag(AccountListTags.SEARCH_BUTTON).assertDoesNotExist()
        composeRule.onNodeWithTag(AccountListTags.RING, useUnmergedTree = true).assertDoesNotExist()
        composeRule.assertNoNodeMentions(
            "GitHub", "alice@example.com", "Example Mail", "bob",
            "123456", "123 456", "1 2 3 4 5 6", "654 321", "6 5 4 3 2 1", "755 224",
        )
    }
}
