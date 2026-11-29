package io.github.lucateam_wt.tumbler.ui.accounts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long a copied code stays on the clipboard when "Clear copied codes" is on. */
internal const val CLEAR_COPIED_CODE_AFTER_MILLIS = 30_000L

/** The label every clip of a copied code carries. */
internal const val CODE_CLIP_LABEL = "OTP"

/**
 * What the clipboard says about its current clip, without its text.
 *
 * @property timestamp when the system stored the clip (`ClipDescription.getTimestamp`), so a
 *   later clip with the same label is told apart.
 */
internal data class ClipInfo(val label: String?, val timestamp: Long)

/** The system clipboard as copied codes need it; the app's is [SystemCodeClipboard]. */
internal interface CodeClipboard {

    /** Whether the clipboard can be read while the app's window has no focus (only below API 29). */
    val readableWithoutFocus: Boolean

    /** Puts [code] on the clipboard and returns the stored clip's [ClipInfo], or `null` if it cannot be read back. */
    fun put(code: String): ClipInfo?

    /** The current clip's [ClipInfo]; `null` if there is none or it cannot be read now. */
    fun currentInfo(): ClipInfo?

    /** The current clip's text; `null` if there is none or it cannot be read now. */
    fun currentText(): String?

    fun clear()
}

/**
 * Copies codes and, while [enabled] ("Clear copied codes", default on), removes a copied code
 * from the clipboard [delayMillis] after the copy, but only if the clipboard still holds that
 * same clip: the same label and system timestamp, and the same text. Anything copied since, by
 * this app or another, is never touched. The text is read only after the label and timestamp
 * matched, so the app never reads another app's clip (Android 12+ would show a "pasted from
 * your clipboard" message).
 *
 * From Android 10 an app can read the clipboard only while its window has focus. When the time
 * is up while the app is in the background, the check waits until [onFocusChanged] reports
 * focus again; if the process ends first, the code stays on the clipboard (Android 13+ clears
 * it after an hour by itself). [clock] is `SystemClock.elapsedRealtime` in the app, which also
 * counts deep sleep. The code is held in memory until the check, never stored or logged.
 *
 * Call it from the main thread only; [scope] runs on it.
 */
internal class CopiedCodeClearer(
    private val clipboard: CodeClipboard,
    private val enabled: () -> Boolean,
    private val clock: () -> Long,
    private val scope: CoroutineScope,
    private val delayMillis: Long = CLEAR_COPIED_CODE_AFTER_MILLIS,
) {
    private class Pending(val code: String, val info: ClipInfo?, val dueAt: Long)

    private var pending: Pending? = null
    private var timer: Job? = null
    private var focused = false

    /** Copies [code] (tap on a row, or Copy in its menu) and schedules its removal. */
    fun copy(code: String) {
        forget()
        val info = clipboard.put(code)
        if (!enabled()) return
        pending = Pending(code, info, clock() + delayMillis)
        timer = scope.launch {
            delay(delayMillis)
            check()
        }
    }

    /** The activity's window gained or lost focus; with focus, an overdue check runs now. */
    fun onFocusChanged(hasFocus: Boolean) {
        focused = hasFocus
        if (hasFocus) check()
    }

    private fun check() {
        val copied = pending ?: return
        if (clock() < copied.dueAt) return
        // Unreadable now: wait for focus (a null here would not mean the clip is gone).
        if (!focused && !clipboard.readableWithoutFocus) return
        forget()
        if (!enabled()) return
        val current = clipboard.currentInfo() ?: return
        if (!isSameClip(copied.info, current)) return
        if (clipboard.currentText() != copied.code) return
        clipboard.clear()
    }

    private fun forget() {
        pending = null
        timer?.cancel()
        timer = null
    }

    companion object {
        /**
         * Whether [current] is the clip the app put there, described by [copied] (`null` when it
         * could not be read back right after the copy: then the label alone must match, and the
         * text decides).
         */
        internal fun isSameClip(copied: ClipInfo?, current: ClipInfo): Boolean =
            if (copied == null) current.label == CODE_CLIP_LABEL else current == copied
    }
}
