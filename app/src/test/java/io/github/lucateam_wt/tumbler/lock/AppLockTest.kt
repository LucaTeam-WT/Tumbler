package io.github.lucateam_wt.tumbler.lock

import io.github.lucateam_wt.tumbler.settings.FakeSharedPreferences
import io.github.lucateam_wt.tumbler.settings.LockTimeout
import io.github.lucateam_wt.tumbler.settings.SharedPreferencesSettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The process-wide lock: the policy with real settings (over in-memory preferences) and a fake prompt. */
class AppLockTest {

    private var now = 5_000_000L
    private val preferences = FakeSharedPreferences()
    private val settings = SharedPreferencesSettingsRepository(preferences)

    /** Records each prompt; the test answers it with [AppLock.onAuthenticationResult]. */
    private class FakeAuthenticator(var available: Boolean = true) : AppAuthenticator {
        val prompts = mutableListOf<AuthPurpose>()
        override fun isAvailable() = available
        override fun authenticate(purpose: AuthPurpose) {
            prompts += purpose
        }
    }

    private val authenticator = FakeAuthenticator()

    /** A cold start: a new lock over the settings, with the activity's authenticator attached and started. */
    private fun coldStart(lockOn: Boolean, timeout: LockTimeout = LockTimeout.MINUTE_1): AppLock {
        settings.setAppLockEnabled(lockOn)
        settings.setLockTimeout(timeout)
        return AppLock(settings, { now }).also {
            it.attach(authenticator)
            it.onForeground()
        }
    }

    private fun AppLock.awayFor(millis: Long) {
        onBackground()
        now += millis
        onForeground()
    }

    private val locked = LockState.Locked()

    @Test
    fun `a cold start with the lock off shows the app and never prompts`() {
        val lock = coldStart(lockOn = false)

        assertEquals(LockState.Unlocked, lock.state.value)
        assertFalse(lock.takeAutoPrompt())
        lock.awayFor(600_000)
        assertEquals(LockState.Unlocked, lock.state.value)
        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)
    }

    @Test
    fun `a cold start with the lock on is locked and prompts by itself once`() {
        val lock = coldStart(lockOn = true)

        assertEquals(locked, lock.state.value)
        assertTrue(lock.takeAutoPrompt())
        // A rotation recomposes the lock screen: no second automatic prompt.
        assertFalse(lock.takeAutoPrompt())
    }

    @Test
    fun `a successful prompt unlocks`() {
        val lock = coldStart(lockOn = true)

        lock.unlock()
        assertEquals(listOf(AuthPurpose.UNLOCK), authenticator.prompts)
        assertEquals(locked, lock.state.value)

        lock.onAuthenticationResult(AuthResult.SUCCESS)

        assertEquals(LockState.Unlocked, lock.state.value)
    }

    @Test
    fun `a cancelled prompt stays locked and the button prompts again`() {
        val lock = coldStart(lockOn = true)
        lock.unlock()

        lock.onAuthenticationResult(AuthResult.CANCELLED)

        assertEquals(locked, lock.state.value)
        assertFalse("no automatic prompt after a cancel", lock.takeAutoPrompt())
        lock.unlock()
        assertEquals(listOf(AuthPurpose.UNLOCK, AuthPurpose.UNLOCK), authenticator.prompts)
    }

    @Test
    fun `a failed prompt stays locked and says so until the next try`() {
        val lock = coldStart(lockOn = true)
        lock.unlock()

        lock.onAuthenticationResult(AuthResult.FAILED)
        assertEquals(LockState.Locked(failed = true), lock.state.value)

        lock.unlock()
        assertEquals(locked, lock.state.value)
        lock.onAuthenticationResult(AuthResult.SUCCESS)
        assertEquals(LockState.Unlocked, lock.state.value)
    }

    @Test
    fun `a result without a prompt is ignored`() {
        val lock = coldStart(lockOn = true)

        lock.onAuthenticationResult(AuthResult.SUCCESS)

        assertEquals(locked, lock.state.value)
    }

    @Test
    fun `one prompt gives one result`() {
        val lock = coldStart(lockOn = true)
        lock.unlock()
        lock.onAuthenticationResult(AuthResult.CANCELLED)

        // A late second callback for the same prompt must not unlock.
        lock.onAuthenticationResult(AuthResult.SUCCESS)

        assertEquals(locked, lock.state.value)
    }

    @Test
    fun `without an attached authenticator nothing is prompted and nothing unlocks`() {
        settings.setAppLockEnabled(true)
        val lock = AppLock(settings, { now })

        lock.unlock()
        lock.onAuthenticationResult(AuthResult.SUCCESS)

        assertEquals(locked, lock.state.value)
    }

    @Test
    fun `a return after the timeout locks and prompts by itself again`() {
        val lock = coldStart(lockOn = true, timeout = LockTimeout.SECONDS_30)
        lock.takeAutoPrompt()
        lock.unlock()
        lock.onAuthenticationResult(AuthResult.SUCCESS)

        lock.awayFor(29_999)
        assertEquals(LockState.Unlocked, lock.state.value)

        lock.awayFor(30_000)
        assertEquals(locked, lock.state.value)
        assertTrue(lock.takeAutoPrompt())
    }

    @Test
    fun `immediately locks on every return`() {
        val lock = coldStart(lockOn = true, timeout = LockTimeout.IMMEDIATELY)
        repeat(3) {
            lock.unlock()
            lock.onAuthenticationResult(AuthResult.SUCCESS)
            assertEquals(LockState.Unlocked, lock.state.value)

            lock.awayFor(0)

            assertEquals(locked, lock.state.value)
        }
    }

    @Test
    fun `the timeout chosen in Settings applies at the next return`() {
        val lock = coldStart(lockOn = true, timeout = LockTimeout.MINUTES_5)
        lock.unlock()
        lock.onAuthenticationResult(AuthResult.SUCCESS)

        settings.setLockTimeout(LockTimeout.SECONDS_30)
        lock.awayFor(31_000)

        assertEquals(locked, lock.state.value)
    }

    @Test
    fun `the prompt's own stop and start while locked do not undo the unlock`() {
        // Below API 30 the device-credential screen is an activity: it stops ours while locked.
        val lock = coldStart(lockOn = true, timeout = LockTimeout.IMMEDIATELY)
        lock.unlock()
        lock.onBackground()
        now += 20_000
        lock.onAuthenticationResult(AuthResult.SUCCESS)
        lock.onForeground()

        assertEquals(LockState.Unlocked, lock.state.value)
    }

    @Test
    fun `process death locks again`() {
        coldStart(lockOn = true).also {
            it.unlock()
            it.onAuthenticationResult(AuthResult.SUCCESS)
        }

        val afterProcessDeath = AppLock(SharedPreferencesSettingsRepository(preferences), { now })

        assertEquals(locked, afterProcessDeath.state.value)
    }

    @Test
    fun `turning the lock on needs one successful prompt`() {
        val lock = coldStart(lockOn = false)

        lock.turnOn()
        assertEquals(listOf(AuthPurpose.TURN_ON), authenticator.prompts)
        assertFalse("not on before the prompt succeeded", settings.appLockEnabled.value)

        lock.onAuthenticationResult(AuthResult.SUCCESS)

        assertTrue(settings.appLockEnabled.value)
        assertEquals("on", preferences.values[SharedPreferencesSettingsRepository.KEY_APP_LOCK])
        assertEquals("turning it on does not lock the open app", LockState.Unlocked, lock.state.value)
    }

    @Test
    fun `a cancelled or failed turn-on prompt leaves the lock off`() {
        val lock = coldStart(lockOn = false)
        for (result in listOf(AuthResult.CANCELLED, AuthResult.FAILED, AuthResult.UNAVAILABLE)) {
            lock.turnOn()

            lock.onAuthenticationResult(result)

            assertFalse(result.name, settings.appLockEnabled.value)
            assertEquals(result.name, LockState.Unlocked, lock.state.value)
        }
    }

    @Test
    fun `the lock turned on by a prompt locks at the next timed-out return`() {
        val lock = coldStart(lockOn = false, timeout = LockTimeout.IMMEDIATELY)
        lock.turnOn()
        lock.onAuthenticationResult(AuthResult.SUCCESS)

        lock.awayFor(0)

        assertEquals(locked, lock.state.value)
    }

    @Test
    fun `turning it on without a screen lock shows no prompt`() {
        authenticator.available = false
        val lock = coldStart(lockOn = false)

        lock.turnOn()

        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)
        assertFalse(settings.appLockEnabled.value)
        assertFalse(lock.authenticationAvailable.value)
    }

    /** A cold start with the lock on, unlocked by one prompt: the app as Settings sees it. */
    private fun unlockedWithLockOn(timeout: LockTimeout = LockTimeout.MINUTE_1): AppLock =
        coldStart(lockOn = true, timeout = timeout).also {
            it.unlock()
            it.onAuthenticationResult(AuthResult.SUCCESS)
            authenticator.prompts.clear()
        }

    @Test
    fun `turning the lock off with a screen lock needs a prompt first`() {
        val lock = unlockedWithLockOn()

        lock.turnOff()

        assertEquals(listOf(AuthPurpose.TURN_OFF), authenticator.prompts)
        assertTrue("still on before the prompt succeeded", settings.appLockEnabled.value)
        assertEquals(LockState.Unlocked, lock.state.value)
    }

    @Test
    fun `a successful turn-off prompt saves off and keeps the app open`() {
        val lock = unlockedWithLockOn()
        lock.turnOff()

        lock.onAuthenticationResult(AuthResult.SUCCESS)
        lock.awayFor(600_000)

        assertFalse(settings.appLockEnabled.value)
        assertEquals("off", preferences.values[SharedPreferencesSettingsRepository.KEY_APP_LOCK])
        assertEquals(LockState.Unlocked, lock.state.value)
    }

    @Test
    fun `a cancelled, failed or unavailable turn-off prompt leaves the lock on`() {
        val lock = unlockedWithLockOn(timeout = LockTimeout.IMMEDIATELY)
        for (result in listOf(AuthResult.CANCELLED, AuthResult.FAILED, AuthResult.UNAVAILABLE)) {
            lock.turnOff()

            lock.onAuthenticationResult(result)

            assertTrue(result.name, settings.appLockEnabled.value)
            assertEquals(result.name, "on", preferences.values[SharedPreferencesSettingsRepository.KEY_APP_LOCK])
            assertEquals("no failure notice outside the lock screen", LockState.Unlocked, lock.state.value)
        }
        assertEquals(List(3) { AuthPurpose.TURN_OFF }, authenticator.prompts)
        lock.awayFor(0)
        assertEquals("the lock still works", locked, lock.state.value)
    }

    @Test
    fun `a late second result for a turn-off prompt does not turn the lock off`() {
        val lock = unlockedWithLockOn()
        lock.turnOff()
        lock.onAuthenticationResult(AuthResult.CANCELLED)

        lock.onAuthenticationResult(AuthResult.SUCCESS)

        assertTrue(settings.appLockEnabled.value)
    }

    @Test
    fun `an unlock prompt's success does not turn the lock off`() {
        val lock = coldStart(lockOn = true)
        lock.unlock()

        lock.onAuthenticationResult(AuthResult.SUCCESS)

        assertTrue(settings.appLockEnabled.value)
    }

    @Test
    fun `turning the lock off without a screen lock needs no prompt`() {
        authenticator.available = false
        val lock = coldStart(lockOn = true)
        lock.openWhilePaused()

        lock.turnOff()
        lock.awayFor(600_000)

        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)
        assertFalse(settings.appLockEnabled.value)
        assertEquals(LockState.Unlocked, lock.state.value)
    }

    @Test
    fun `turning the lock off checks the screen lock again first`() {
        // Removed while Settings showed: off at once.
        val lock = unlockedWithLockOn()
        authenticator.available = false

        lock.turnOff()

        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)
        assertFalse(settings.appLockEnabled.value)
    }

    @Test
    fun `turning the lock off asks again once the screen lock is back`() {
        authenticator.available = false
        val lock = coldStart(lockOn = true)
        lock.openWhilePaused()
        authenticator.available = true

        lock.turnOff()

        assertEquals(listOf(AuthPurpose.TURN_OFF), authenticator.prompts)
        assertTrue(settings.appLockEnabled.value)
    }

    @Test
    fun `a turn-off prompt that reports no screen lock leaves it on and the next tap turns it off`() {
        val lock = unlockedWithLockOn()
        lock.turnOff()
        authenticator.available = false

        lock.onAuthenticationResult(AuthResult.UNAVAILABLE)
        assertTrue("not a success", settings.appLockEnabled.value)
        assertFalse(lock.authenticationAvailable.value)

        lock.turnOff()

        assertEquals(listOf(AuthPurpose.TURN_OFF), authenticator.prompts)
        assertFalse(settings.appLockEnabled.value)
    }

    @Test
    fun `turning off while already off does nothing`() {
        val lock = coldStart(lockOn = false)

        lock.turnOff()

        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)
        assertFalse(settings.appLockEnabled.value)
        assertEquals(LockState.Unlocked, lock.state.value)
    }

    @Test
    fun `a turn-off credential screen that outlasts the timeout locks, and its success still turns the lock off`() {
        // Below API 30 the credential screen is an activity: it stops ours, and its result
        // arrives after our onStart, when the timeout may already have locked the app.
        val lock = unlockedWithLockOn(timeout = LockTimeout.IMMEDIATELY)
        lock.turnOff()
        lock.awayFor(5_000)
        assertEquals(locked, lock.state.value)

        lock.onAuthenticationResult(AuthResult.SUCCESS)

        assertFalse(settings.appLockEnabled.value)
        assertEquals(LockState.Unlocked, lock.state.value)
        assertFalse(lock.takeAutoPrompt())
    }

    @Test
    fun `a cancelled turn-off credential screen that outlasts the timeout stays locked and on`() {
        val lock = unlockedWithLockOn(timeout = LockTimeout.IMMEDIATELY)
        lock.turnOff()
        lock.awayFor(5_000)

        lock.onAuthenticationResult(AuthResult.CANCELLED)

        assertTrue(settings.appLockEnabled.value)
        assertEquals(locked, lock.state.value)
        assertTrue("the lock screen prompts by itself", lock.takeAutoPrompt())
    }

    @Test
    fun `without a screen lock the lock is paused, never a lockout`() {
        authenticator.available = false
        val lock = coldStart(lockOn = true)

        assertEquals(LockState.Locked(paused = true), lock.state.value)
        assertFalse("no automatic prompt while paused", lock.takeAutoPrompt())
        lock.unlock()
        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)

        lock.openWhilePaused()

        assertEquals(LockState.Unlocked, lock.state.value)
        assertTrue("the setting stays on", settings.appLockEnabled.value)
    }

    @Test
    fun `the lock pauses when the screen lock is removed while the app is away`() {
        val lock = coldStart(lockOn = true, timeout = LockTimeout.IMMEDIATELY)
        lock.unlock()
        lock.onAuthenticationResult(AuthResult.SUCCESS)

        authenticator.available = false
        lock.awayFor(0)

        assertEquals(LockState.Locked(paused = true), lock.state.value)
    }

    @Test
    fun `the lock works again once the screen lock is back`() {
        authenticator.available = false
        val lock = coldStart(lockOn = true)
        authenticator.available = true

        lock.openWhilePaused()

        assertEquals("a prompt is needed after all", locked, lock.state.value)
        lock.unlock()
        assertEquals(listOf(AuthPurpose.UNLOCK), authenticator.prompts)
    }

    @Test
    fun `a prompt that reports no screen lock pauses the lock when the device agrees`() {
        val lock = coldStart(lockOn = true)
        lock.unlock()
        authenticator.available = false

        lock.onAuthenticationResult(AuthResult.UNAVAILABLE)

        assertEquals(LockState.Locked(paused = true), lock.state.value)
    }

    @Test
    fun `a prompt that reports no screen lock while the device has one shows a failure`() {
        val lock = coldStart(lockOn = true)
        lock.unlock()

        lock.onAuthenticationResult(AuthResult.UNAVAILABLE)

        assertEquals(LockState.Locked(failed = true), lock.state.value)
    }

    @Test
    fun `open while paused does nothing when the app is not locked`() {
        val lock = coldStart(lockOn = false)

        lock.openWhilePaused()

        assertEquals(LockState.Unlocked, lock.state.value)
    }

    @Test
    fun `a newer activity's authenticator stays when the old one detaches`() {
        val lock = coldStart(lockOn = true)
        val newer = FakeAuthenticator()
        lock.attach(newer)

        lock.detach(authenticator)
        lock.unlock()

        assertEquals(listOf(AuthPurpose.UNLOCK), newer.prompts)
        assertEquals(emptyList<AuthPurpose>(), authenticator.prompts)
    }

    @Test
    fun `prompt errors map to cancelled, unavailable or failed`() {
        // androidx.biometric BiometricPrompt error codes (constants, inlined at compile time).
        val cancelled = listOf(10, 13, 5, 3) // user canceled, negative button, canceled, timeout
        val unavailable = listOf(12, 1, 11, 14) // no hardware, hardware unavailable, none enrolled, no credential
        val failed = listOf(7, 9, 2, 4, 8, 15, 42) // lockout, permanent lockout, unable to process, no space, vendor, ...
        cancelled.forEach { assertEquals("$it", AuthResult.CANCELLED, authResultForPromptError(it)) }
        unavailable.forEach { assertEquals("$it", AuthResult.UNAVAILABLE, authResultForPromptError(it)) }
        failed.forEach { assertEquals("$it", AuthResult.FAILED, authResultForPromptError(it)) }
    }
}
