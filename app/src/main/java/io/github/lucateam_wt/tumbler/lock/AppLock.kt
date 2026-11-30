package io.github.lucateam_wt.tumbler.lock

import io.github.lucateam_wt.tumbler.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the root of the UI shows. */
sealed interface LockState {

    /** The app's content. */
    data object Unlocked : LockState

    /**
     * The lock screen only; nothing of the app's content is composed.
     *
     * @property paused the device has no screen lock any more: the screen says so and lets the
     *   user in without a prompt (never a lockout).
     * @property failed the last prompt ended with an error; the screen says so.
     */
    data class Locked(val paused: Boolean = false, val failed: Boolean = false) : LockState
}

/**
 * The app lock for the whole process: a [LockPolicy] fed by the activity's start and stop, the
 * settings, and the outcome of the [AppAuthenticator] the current activity attached. Pure Kotlin;
 * it lives in `AppContainer`, so it survives a configuration change but not process death (a new
 * process starts locked when the lock is on).
 *
 * It is a UI gate only: nothing here is bound to a Keystore key, and the accounts are read and
 * decrypted behind the lock screen as before (see SECURITY.md).
 *
 * Call it from the main thread only.
 */
class AppLock(private val settings: SettingsRepository, clock: () -> Long) {

    private val policy = LockPolicy(clock, lockEnabledAtStart = settings.appLockEnabled.value)

    private var authenticator: AppAuthenticator? = null

    /** The purpose of the prompt that is showing; a result without one is ignored. */
    private var pending: AuthPurpose? = null

    private var failed = false

    /** The lock screen should show the prompt by itself once: set each time the app becomes locked. */
    private var autoPromptDue = policy.isLocked

    private val available = MutableStateFlow(true)

    /** Whether the device can authenticate (has a secure screen lock), as last checked. */
    val authenticationAvailable: StateFlow<Boolean> = available.asStateFlow()

    private val _state = MutableStateFlow(current())

    val state: StateFlow<LockState> = _state.asStateFlow()

    /** The activity's authenticator; call from `onCreate`. */
    fun attach(authenticator: AppAuthenticator) {
        this.authenticator = authenticator
        refreshAvailability()
        publish()
    }

    /** Call from `onDestroy`; a newer activity's authenticator stays. */
    fun detach(authenticator: AppAuthenticator) {
        if (this.authenticator === authenticator) this.authenticator = null
    }

    /** The activity started. After a configuration change nothing was recorded, so nothing changes. */
    fun onForeground() {
        refreshAvailability()
        if (policy.onForeground(settings.appLockEnabled.value, settings.lockTimeout.value)) {
            autoPromptDue = true
            failed = false
        }
        publish()
    }

    /** The activity stopped, not for a configuration change. */
    fun onBackground() {
        policy.onBackground(settings.appLockEnabled.value)
    }

    /**
     * `true` once after the app became locked, when the lock screen should show the prompt by
     * itself; never while paused. Later prompts come from the Unlock button.
     */
    fun takeAutoPrompt(): Boolean {
        val shown = _state.value as? LockState.Locked ?: return false
        if (!autoPromptDue) return false
        autoPromptDue = false
        return !shown.paused
    }

    /** The Unlock button (and the automatic prompt): shows the system prompt. */
    fun unlock() {
        val shown = _state.value as? LockState.Locked ?: return
        if (shown.paused) return
        start(AuthPurpose.UNLOCK)
    }

    /**
     * Opens the app while the lock is paused (no screen lock on the device). Checks again first:
     * if a screen lock came back meanwhile, the prompt is needed after all.
     */
    fun openWhilePaused() {
        refreshAvailability()
        if (policy.isLocked && !available.value) policy.unlock()
        publish()
    }

    /** The Settings switch turned on: asks for one successful authentication before the lock is saved as on. */
    fun turnOn() {
        if (settings.appLockEnabled.value) return
        refreshAvailability()
        if (!available.value) {
            publish()
            return
        }
        start(AuthPurpose.TURN_ON)
    }

    /**
     * The Settings switch turned off: asks for one successful authentication before the lock is
     * saved as off, like [turnOn], so whoever holds the open app cannot remove the lock quietly.
     * Without a screen lock (the lock is paused, no prompt could work) it turns off at once, so
     * the owner is never stuck with a lock they cannot turn off.
     */
    fun turnOff() {
        if (!settings.appLockEnabled.value) return
        refreshAvailability()
        if (available.value) {
            start(AuthPurpose.TURN_OFF)
            return
        }
        disable()
    }

    /**
     * The outcome of the prompt [unlock], [turnOn] or [turnOff] showed. Only a success changes
     * the setting; a turn-off prompt that did not succeed leaves the lock on.
     */
    fun onAuthenticationResult(result: AuthResult) {
        val purpose = pending ?: return
        pending = null
        when (result) {
            AuthResult.SUCCESS -> {
                when (purpose) {
                    AuthPurpose.UNLOCK -> Unit
                    AuthPurpose.TURN_ON -> settings.setAppLockEnabled(true)
                    AuthPurpose.TURN_OFF -> settings.setAppLockEnabled(false)
                }
                policy.unlock()
                failed = false
            }
            AuthResult.CANCELLED -> Unit
            AuthResult.FAILED -> failed = purpose == AuthPurpose.UNLOCK
            AuthResult.UNAVAILABLE -> {
                refreshAvailability()
                // Still available by the check: the prompt failed for another reason.
                failed = purpose == AuthPurpose.UNLOCK && available.value
            }
        }
        publish()
    }

    /** Saves the lock as off without a prompt (none could work); the app is unlocked anyway while Settings shows. */
    private fun disable() {
        settings.setAppLockEnabled(false)
        policy.unlock()
        failed = false
        publish()
    }

    private fun start(purpose: AuthPurpose) {
        val authenticator = authenticator ?: return
        pending = purpose
        // Any prompt counts as the one the lock screen shows by itself.
        if (purpose == AuthPurpose.UNLOCK) autoPromptDue = false
        failed = false
        publish()
        authenticator.authenticate(purpose)
    }

    private fun refreshAvailability() {
        authenticator?.let { available.value = it.isAvailable() }
    }

    private fun current(): LockState =
        if (policy.isLocked) LockState.Locked(paused = !available.value, failed = failed) else LockState.Unlocked

    private fun publish() {
        _state.value = current()
    }
}
