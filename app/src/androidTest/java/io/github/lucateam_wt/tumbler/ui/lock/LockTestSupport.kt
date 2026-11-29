package io.github.lucateam_wt.tumbler.ui.lock

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import io.github.lucateam_wt.tumbler.lock.AppAuthenticator
import io.github.lucateam_wt.tumbler.lock.AppLock
import io.github.lucateam_wt.tumbler.lock.AuthPurpose
import io.github.lucateam_wt.tumbler.lock.AuthResult
import io.github.lucateam_wt.tumbler.settings.SharedPreferencesSettingsRepository

/**
 * Stands for the system prompt: records each [authenticate] and lets the test answer it with
 * [complete], which reaches the lock the way the real prompt's callback does.
 */
internal class FakeAppAuthenticator(var available: Boolean = true) : AppAuthenticator {

    val prompts = mutableListOf<AuthPurpose>()
    lateinit var lock: AppLock

    override fun isAvailable() = available

    override fun authenticate(purpose: AuthPurpose) {
        prompts += purpose
    }

    /** Ends the prompt that is showing, on the main thread like the real callback. */
    fun complete(result: AuthResult) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { lock.onAuthenticationResult(result) }
    }
}

/**
 * Settings in a file of their own (never the app's `tumbler_settings`, which holds the real
 * choices of whoever runs the tests on their phone), emptied before use. Call [deleteTestSettings]
 * when done.
 */
internal fun testSettings(): SharedPreferencesSettingsRepository {
    val preferences = targetContext().getSharedPreferences(TEST_SETTINGS_FILE, Context.MODE_PRIVATE)
    preferences.edit().clear().commit()
    return SharedPreferencesSettingsRepository(preferences)
}

internal fun deleteTestSettings() {
    targetContext().deleteSharedPreferences(TEST_SETTINGS_FILE)
}

private const val TEST_SETTINGS_FILE = "tumbler_settings_lock_test"

private fun targetContext(): Context = InstrumentationRegistry.getInstrumentation().targetContext

/**
 * A lock made like the app's at a cold start, with [authenticator] attached and the activity
 * started, on the main thread. [clock] stands for `elapsedRealtime`.
 */
internal fun startedLock(settings: SharedPreferencesSettingsRepository, authenticator: FakeAppAuthenticator, clock: () -> Long): AppLock {
    lateinit var lock: AppLock
    InstrumentationRegistry.getInstrumentation().runOnMainSync {
        lock = AppLock(settings, clock)
        authenticator.lock = lock
        lock.attach(authenticator)
        lock.onForeground()
    }
    return lock
}

/**
 * Fails if any node of the whole semantics tree (unmerged, so nothing hides inside a merged
 * row) mentions one of [needles] in its text, content description, state description, editable
 * text or custom action labels (the account rows offer TalkBack actions named after the account).
 */
internal fun ComposeTestRule.assertNoNodeMentions(vararg needles: String) {
    val nodes = onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    val found = nodes.flatMap { node ->
        val config = node.config
        val texts = buildList {
            config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
            config.getOrNull(SemanticsProperties.ContentDescription)?.let { addAll(it) }
            config.getOrNull(SemanticsProperties.StateDescription)?.let { add(it) }
            config.getOrNull(SemanticsProperties.EditableText)?.let { add(it.text) }
            config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.CustomActions)?.forEach { add(it.label) }
        }
        texts.filter { text -> needles.any { text.contains(it) } }.map { "node ${node.id}: \"$it\"" }
    }
    if (found.isNotEmpty()) throw AssertionError("Found while it must be absent:\n" + found.joinToString("\n"))
}
