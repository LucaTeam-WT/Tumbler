package io.github.lucateam_wt.tumbler.lock

import io.github.lucateam_wt.tumbler.settings.LockTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockPolicyTest {

    /** Stands for `SystemClock.elapsedRealtime`; tests move it by hand. */
    private var now = 1_000_000L

    private fun policy(enabledAtStart: Boolean) = LockPolicy({ now }, enabledAtStart)

    /** An unlocked policy with the lock on, as after a successful unlock. */
    private fun unlocked(): LockPolicy = policy(enabledAtStart = true).also { it.unlock() }

    /** Background for [millis], then foreground; returns whether that return locked. */
    private fun LockPolicy.awayFor(millis: Long, timeout: LockTimeout, enabled: Boolean = true): Boolean {
        onBackground(enabled)
        now += millis
        return onForeground(enabled, timeout)
    }

    @Test
    fun `a cold start is locked when the lock is on and unlocked when it is off`() {
        assertTrue(policy(enabledAtStart = true).isLocked)
        assertFalse(policy(enabledAtStart = false).isLocked)
    }

    @Test
    fun `process death locks again, however short the time away`() {
        val first = unlocked()
        assertFalse(first.isLocked)

        // A new process makes a new policy; nothing of the old one survives.
        assertTrue(policy(enabledAtStart = true).isLocked)
    }

    @Test
    fun `unlock opens the app`() {
        val policy = policy(enabledAtStart = true)

        policy.unlock()

        assertFalse(policy.isLocked)
    }

    @Test
    fun `every timeout locks at its limit and not one millisecond before`() {
        for (timeout in LockTimeout.entries.filter { it != LockTimeout.IMMEDIATELY }) {
            val before = unlocked()
            assertFalse("$timeout: 1 ms before the limit", before.awayFor(timeout.millis - 1, timeout))
            assertFalse(before.isLocked)

            val atLimit = unlocked()
            assertTrue("$timeout: at the limit", atLimit.awayFor(timeout.millis, timeout))
            assertTrue(atLimit.isLocked)

            val after = unlocked()
            assertTrue("$timeout: past the limit", after.awayFor(timeout.millis + 1, timeout))
            assertTrue(after.isLocked)
        }
    }

    @Test
    fun `the timeout values are the four choices`() {
        assertEquals(
            listOf(0L, 30_000L, 60_000L, 300_000L),
            LockTimeout.entries.map { it.millis },
        )
    }

    @Test
    fun `immediately locks on every return, even after no time at all`() {
        val policy = unlocked()

        assertTrue(policy.awayFor(0, LockTimeout.IMMEDIATELY))
        assertTrue(policy.isLocked)

        policy.unlock()
        assertTrue(policy.awayFor(1, LockTimeout.IMMEDIATELY))
    }

    @Test
    fun `a clock that went backwards locks`() {
        val policy = unlocked()

        assertTrue(policy.awayFor(-1, LockTimeout.MINUTES_5))
        assertTrue(LockPolicy.timedOut(Long.MIN_VALUE, LockTimeout.MINUTES_5))
    }

    @Test
    fun `a very long time away locks without overflow`() {
        now = 0
        val policy = unlocked()

        assertTrue(policy.awayFor(Long.MAX_VALUE, LockTimeout.MINUTES_5))
    }

    @Test
    fun `a return without a background before it changes nothing`() {
        val policy = unlocked()

        assertFalse(policy.onForeground(lockEnabled = true, timeout = LockTimeout.IMMEDIATELY))
        assertFalse(policy.isLocked)
    }

    @Test
    fun `the time away is counted from the first background, not a later one`() {
        val policy = unlocked()
        policy.onBackground(lockEnabled = true)
        now += 40_000
        // A second stop without a start in between (should not happen) must not restart the clock.
        policy.onBackground(lockEnabled = true)
        now += 20_000

        assertTrue(policy.onForeground(lockEnabled = true, timeout = LockTimeout.MINUTE_1))
    }

    @Test
    fun `each return measures only its own time away`() {
        val policy = unlocked()

        assertFalse(policy.awayFor(50_000, LockTimeout.MINUTE_1))
        // Time spent in the foreground does not count.
        now += 600_000
        assertFalse(policy.awayFor(50_000, LockTimeout.MINUTE_1))
        assertFalse(policy.isLocked)
    }

    @Test
    fun `the timeout of the return decides, not the one at the background`() {
        val policy = unlocked()
        policy.onBackground(lockEnabled = true)
        now += 40_000

        // The user cannot change it while away, but a change must take effect at the next return.
        assertTrue(policy.onForeground(lockEnabled = true, timeout = LockTimeout.SECONDS_30))
    }

    @Test
    fun `with the lock off nothing locks`() {
        val policy = policy(enabledAtStart = false)

        assertFalse(policy.awayFor(Long.MAX_VALUE / 2, LockTimeout.IMMEDIATELY, enabled = false))
        assertFalse(policy.isLocked)
    }

    @Test
    fun `a background while the lock was off does not count after it is turned on`() {
        val policy = policy(enabledAtStart = false)
        policy.onBackground(lockEnabled = false)
        now += 600_000

        assertFalse(policy.onForeground(lockEnabled = true, timeout = LockTimeout.IMMEDIATELY))
        assertFalse(policy.isLocked)
    }

    @Test
    fun `turning the lock off while away keeps the app open on return`() {
        val policy = unlocked()
        policy.onBackground(lockEnabled = true)
        now += 600_000

        assertFalse(policy.onForeground(lockEnabled = false, timeout = LockTimeout.IMMEDIATELY))
        assertFalse(policy.isLocked)
    }

    @Test
    fun `a background while locked is not remembered, so a later unlock is not undone on return`() {
        // The system prompt or the device-credential screen can stop the activity while locked.
        val policy = policy(enabledAtStart = true)
        policy.onBackground(lockEnabled = true)
        now += 600_000
        policy.unlock()

        assertFalse(policy.onForeground(lockEnabled = true, timeout = LockTimeout.IMMEDIATELY))
        assertFalse(policy.isLocked)
    }

    @Test
    fun `a return while already locked reports no new lock`() {
        val policy = policy(enabledAtStart = true)

        assertFalse(policy.awayFor(600_000, LockTimeout.IMMEDIATELY))
        assertTrue(policy.isLocked)
    }

    @Test
    fun `unlock forgets a pending background`() {
        val policy = unlocked()
        policy.onBackground(lockEnabled = true)
        now += 600_000
        policy.unlock()

        assertFalse(policy.onForeground(lockEnabled = true, timeout = LockTimeout.IMMEDIATELY))
    }
}
