package io.github.lucateam_wt.tumbler.ui.accounts

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

/**
 * [CodeClipboard] over the system [ClipboardManager]. A copied code's clip is labelled
 * [CODE_CLIP_LABEL] and, on Android 13+, marked sensitive, so the system hides it in the
 * clipboard preview. A read the system refuses counts as "cannot read now".
 */
internal class SystemCodeClipboard(context: Context) : CodeClipboard {

    private val manager: ClipboardManager = context.getSystemService(ClipboardManager::class.java)

    override val readableWithoutFocus: Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

    override fun put(code: String): ClipInfo? {
        val clip = ClipData.newPlainText(CODE_CLIP_LABEL, code)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        manager.setPrimaryClip(clip)
        // The app has focus right after the user's tap, so the stored clip's timestamp is readable.
        return currentInfo()
    }

    override fun currentInfo(): ClipInfo? = try {
        manager.primaryClipDescription?.let { ClipInfo(it.label?.toString(), it.timestamp) }
    } catch (_: SecurityException) {
        null
    }

    override fun currentText(): String? = try {
        manager.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
    } catch (_: SecurityException) {
        null
    }

    override fun clear() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.clearPrimaryClip()
        } else {
            manager.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    }
}
