package io.github.lucateam_wt.tumbler.ui

import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Sets or clears `FLAG_SECURE` on this window: while set, the system refuses screenshots and
 * screen recordings of it (they show black), and the recent-apps screen shows no thumbnail of
 * it. It does not stop a camera, or system-level tools that capture the display.
 */
internal fun Window.setScreenshotsBlocked(blocked: Boolean) {
    if (blocked) {
        addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

/**
 * Keeps `FLAG_SECURE` on the activity's window in line with [blocked] ("Block screenshots and
 * hide in recent apps" in Settings): applied at once, so before the first frame when called from
 * `onCreate`, and again on every change for the activity's whole life. Compose dialogs and popups
 * (dialogs, menus) use `SecureFlagPolicy.Inherit` by default and copy the flag from this window
 * when they are shown and on each update (checked in the Compose UI 1.12.1 sources), so every
 * screen and dialog of the app is covered. The system prompt of the app lock is drawn by the
 * system, not by the app.
 */
internal fun ComponentActivity.blockScreenshotsWhile(blocked: StateFlow<Boolean>) {
    window.setScreenshotsBlocked(blocked.value)
    lifecycleScope.launch { blocked.collect { window.setScreenshotsBlocked(it) } }
}
