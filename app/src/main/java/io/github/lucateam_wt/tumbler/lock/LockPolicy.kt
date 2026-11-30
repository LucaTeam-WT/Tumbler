package io.github.lucateam_wt.tumbler.lock

import io.github.lucateam_wt.tumbler.settings.LockTimeout

/**
 * Decides whether the app is locked. Pure Kotlin with an injected [clock] (in the app
 * `SystemClock.elapsedRealtime`, which counts deep sleep and never follows the wall clock), so
 * every transition is tested on the JVM.
 *
 * - A new policy (a cold start, also after process death) is locked when the lock is on.
 * - [onBackground] remembers when the app went to the background, only while it is unlocked and
 *   the lock is on; a later one before [onForeground] keeps the first time.
 * - [onForeground] locks when that time is at least the timeout ago ([timedOut]); with
 *   [LockTimeout.IMMEDIATELY] every return locks. A clock that went backwards locks too.
 * - Only [unlock] (a successful authentication, or turning the lock on or off) unlocks.
 *
 * Not thread-safe: call it from one thread (the main thread in the app).
 */
class LockPolicy(private val clock: () -> Long, lockEnabledAtStart: Boolean) {

    /** Whether the app's content must be hidden behind the lock screen. */
    var isLocked: Boolean = lockEnabledAtStart
        private set

    /** When the app went to the background while unlocked; `null` when it did not since the last return. */
    private var backgroundSince: Long? = null

    /** The app went to the background (not for a configuration change). */
    fun onBackground(lockEnabled: Boolean) {
        if (lockEnabled && !isLocked && backgroundSince == null) backgroundSince = clock()
    }

    /**
     * The app came back to the foreground. Returns `true` if this return locked the app, so the
     * caller can show the system prompt once.
     */
    fun onForeground(lockEnabled: Boolean, timeout: LockTimeout): Boolean {
        val since = backgroundSince ?: return false
        backgroundSince = null
        if (!lockEnabled || isLocked) return false
        if (!timedOut(clock() - since, timeout)) return false
        isLocked = true
        return true
    }

    /** Unlocks after a successful authentication, or because the lock was turned on or off. */
    fun unlock() {
        isLocked = false
        backgroundSince = null
    }

    companion object {
        /**
         * Whether [elapsedMillis] in the background lock the app with [timeout]: at least the
         * timeout (so the exact limit locks), or a negative time (a clock that went backwards,
         * which cannot be trusted).
         */
        fun timedOut(elapsedMillis: Long, timeout: LockTimeout): Boolean =
            elapsedMillis < 0 || elapsedMillis >= timeout.millis
    }
}
