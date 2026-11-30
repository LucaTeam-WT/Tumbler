package io.github.lucateam_wt.tumbler.lock

/** Why the system prompt is shown; only its title differs. */
enum class AuthPurpose {
    /** Open the locked app. */
    UNLOCK,

    /** Turn the app lock on in Settings: one success first, so the user cannot lock themselves out. */
    TURN_ON,

    /** Turn the app lock off in Settings: one success first, unless the device has no screen lock. */
    TURN_OFF,
}

/** The outcome of one [AppAuthenticator.authenticate]. */
enum class AuthResult {
    SUCCESS,

    /** The user (or the system, for example when the app left the screen) dismissed the prompt. */
    CANCELLED,

    /** The prompt ended with an error, such as too many attempts. */
    FAILED,

    /** The device has no screen lock (or biometric) the prompt could use. */
    UNAVAILABLE,
}

/**
 * Asks the user to prove it is them: a strong biometric or the device PIN, pattern or password.
 * The app's implementation is `BiometricAppAuthenticator`; UI tests use a fake. Each
 * [authenticate] reports exactly one [AuthResult] later, through the callback the implementation
 * was made with (in the app `AppLock.onAuthenticationResult`), on the main thread.
 */
interface AppAuthenticator {

    /** Whether [authenticate] can work now: the device has a secure screen lock. */
    fun isAvailable(): Boolean

    /** Shows the system prompt for [purpose]. */
    fun authenticate(purpose: AuthPurpose)
}
