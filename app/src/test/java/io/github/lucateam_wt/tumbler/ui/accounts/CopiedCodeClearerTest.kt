package io.github.lucateam_wt.tumbler.ui.accounts

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CopiedCodeClearerTest {

    /** A clipboard in memory. Each stored clip gets the next timestamp, like the system's. */
    private class FakeClipboard(override val readableWithoutFocus: Boolean = false) : CodeClipboard {
        var label: String? = null
        var text: String? = null
        var timestamp = 0L
        private var nextTimestamp = 1_000L

        /** False stands for Android refusing reads (the app's window has no focus). */
        var readable = true
        var clears = 0
        var textReads = 0
        var readBackFails = false

        fun storeFromAnotherApp(label: String?, text: String) {
            this.label = label
            this.text = text
            timestamp = nextTimestamp++
        }

        override fun put(code: String): ClipInfo? {
            storeFromAnotherApp(CODE_CLIP_LABEL, code)
            return if (readBackFails) null else currentInfo()
        }

        override fun currentInfo(): ClipInfo? = if (!readable || text == null) null else ClipInfo(label, timestamp)

        override fun currentText(): String? {
            textReads++
            return if (readable) text else null
        }

        override fun clear() {
            clears++
            label = null
            text = null
        }
    }

    private var clearEnabled = true

    private fun TestScope.clearer(clipboard: FakeClipboard) = CopiedCodeClearer(
        clipboard = clipboard,
        enabled = { clearEnabled },
        clock = { testScheduler.currentTime },
        scope = this,
    ).also { it.onFocusChanged(true) }

    private val after = CLEAR_COPIED_CODE_AFTER_MILLIS

    @Test
    fun `the delay is 30 seconds`() {
        assertEquals(30_000L, CLEAR_COPIED_CODE_AFTER_MILLIS)
    }

    @Test
    fun `a copied code is removed after 30 seconds, not before`() = runTest {
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)

        clearer.copy("123456")
        assertEquals("123456", clipboard.text)
        advanceTimeBy(after - 1)
        runCurrent()
        assertEquals("still there 1 ms before", "123456", clipboard.text)

        advanceTimeBy(1)
        runCurrent()

        assertNull(clipboard.text)
        assertEquals(1, clipboard.clears)
    }

    @Test
    fun `another app's clip copied since is never touched and its text never read`() = runTest {
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)
        clearer.copy("123456")

        clipboard.storeFromAnotherApp("Notes", "my shopping list")
        advanceTimeBy(after + 1)
        runCurrent()

        assertEquals("my shopping list", clipboard.text)
        assertEquals(0, clipboard.clears)
        assertEquals("no read of a clip that is not ours", 0, clipboard.textReads)
    }

    @Test
    fun `a later clip with the same label is not ours`() = runTest {
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)
        clearer.copy("123456")

        // Another app happens to use the label "OTP"; its timestamp differs.
        clipboard.storeFromAnotherApp(CODE_CLIP_LABEL, "123456")
        advanceTimeBy(after + 1)
        runCurrent()

        assertEquals("123456", clipboard.text)
        assertEquals(0, clipboard.clears)
    }

    @Test
    fun `the same label and timestamp with another text is not ours`() = runTest {
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)
        clearer.copy("123456")

        clipboard.text = "654321"
        advanceTimeBy(after + 1)
        runCurrent()

        assertEquals("654321", clipboard.text)
        assertEquals(0, clipboard.clears)
    }

    @Test
    fun `a second copy restarts the time and only the second clip is removed`() = runTest {
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)
        clearer.copy("111111")
        advanceTimeBy(20_000)

        clearer.copy("222222")
        advanceTimeBy(after - 1)
        runCurrent()
        assertEquals("the first copy's timer is gone", "222222", clipboard.text)

        advanceTimeBy(1)
        runCurrent()
        assertNull(clipboard.text)
        assertEquals(1, clipboard.clears)
    }

    @Test
    fun `with the setting off nothing is removed`() = runTest {
        clearEnabled = false
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)

        clearer.copy("123456")
        advanceTimeBy(after * 10)
        runCurrent()

        assertEquals("123456", clipboard.text)
        assertEquals(0, clipboard.clears)
    }

    @Test
    fun `turning the setting off before the time is up keeps the code`() = runTest {
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)
        clearer.copy("123456")

        clearEnabled = false
        advanceTimeBy(after + 1)
        runCurrent()

        assertEquals("123456", clipboard.text)
    }

    @Test
    fun `in the background the check waits for focus, then removes the code`() = runTest {
        val clipboard = FakeClipboard(readableWithoutFocus = false)
        val clearer = clearer(clipboard)
        clearer.copy("123456")

        clearer.onFocusChanged(false)
        clipboard.readable = false
        advanceTimeBy(after + 60_000)
        runCurrent()
        assertEquals("unreadable, so untouched", "123456", clipboard.text)

        clipboard.readable = true
        clearer.onFocusChanged(true)

        assertNull(clipboard.text)
        assertEquals(1, clipboard.clears)
    }

    @Test
    fun `focus before the time is up does not remove the code early`() = runTest {
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)
        clearer.copy("123456")
        advanceTimeBy(10_000)

        clearer.onFocusChanged(false)
        clearer.onFocusChanged(true)

        assertEquals("123456", clipboard.text)
        advanceTimeBy(after)
        runCurrent()
        assertNull(clipboard.text)
    }

    @Test
    fun `below Android 10 the code is removed in the background too`() = runTest {
        val clipboard = FakeClipboard(readableWithoutFocus = true)
        val clearer = clearer(clipboard)
        clearer.copy("123456")
        clearer.onFocusChanged(false)

        advanceTimeBy(after + 1)
        runCurrent()

        assertNull(clipboard.text)
    }

    @Test
    fun `a clipboard emptied meanwhile is left alone and the check is not repeated`() = runTest {
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)
        clearer.copy("123456")
        clipboard.clear()
        val clearsBefore = clipboard.clears

        advanceTimeBy(after + 1)
        runCurrent()
        clipboard.storeFromAnotherApp(CODE_CLIP_LABEL, "123456")
        clearer.onFocusChanged(true)

        assertEquals(clearsBefore, clipboard.clears)
        assertEquals("123456", clipboard.text)
    }

    @Test
    fun `each copy is checked once`() = runTest {
        val clipboard = FakeClipboard()
        val clearer = clearer(clipboard)
        clearer.copy("123456")
        advanceTimeBy(after + 1)
        runCurrent()

        clipboard.storeFromAnotherApp(CODE_CLIP_LABEL, "999999")
        clearer.onFocusChanged(true)
        advanceTimeBy(after * 4)
        runCurrent()

        assertEquals(1, clipboard.clears)
        assertEquals("999999", clipboard.text)
    }

    @Test
    fun `same clip needs the label and the timestamp, or the label alone when the copy was not read back`() {
        val ours = ClipInfo(CODE_CLIP_LABEL, 5L)

        assertTrue(CopiedCodeClearer.isSameClip(ours, ClipInfo(CODE_CLIP_LABEL, 5L)))
        assertFalse(CopiedCodeClearer.isSameClip(ours, ClipInfo(CODE_CLIP_LABEL, 6L)))
        assertFalse(CopiedCodeClearer.isSameClip(ours, ClipInfo("Notes", 5L)))
        assertTrue(CopiedCodeClearer.isSameClip(null, ClipInfo(CODE_CLIP_LABEL, 9L)))
        assertFalse(CopiedCodeClearer.isSameClip(null, ClipInfo(null, 9L)))
    }

    @Test
    fun `a copy whose clip could not be read back is removed when label and text still match`() = runTest {
        val clipboard = FakeClipboard().apply { readBackFails = true }
        val clearer = clearer(clipboard)

        clearer.copy("123456")
        advanceTimeBy(after + 1)
        runCurrent()

        assertNull(clipboard.text)
        assertEquals(1, clipboard.clears)
    }
}
