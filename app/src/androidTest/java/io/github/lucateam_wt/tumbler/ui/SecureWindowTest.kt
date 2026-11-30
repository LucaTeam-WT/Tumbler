package io.github.lucateam_wt.tumbler.ui

import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * `FLAG_SECURE` through [blockScreenshotsWhile], the function `MainActivity` calls in `onCreate`:
 * on the activity window at once and after each change, and on a Material dialog's own window
 * (Compose dialogs inherit it).
 */
class SecureWindowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val blocked = MutableStateFlow(true)

    /** The window of the dialog that is showing, captured from inside it. */
    private var dialogWindow: Window? = null
    private var dialogShown by mutableStateOf(false)

    private fun Window.isSecure() = (attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0

    private fun start() {
        composeRule.runOnUiThread { composeRule.activity.blockScreenshotsWhile(blocked) }
        composeRule.setContent {
            if (dialogShown) {
                AlertDialog(
                    onDismissRequest = { dialogShown = false },
                    confirmButton = { TextButton(onClick = { dialogShown = false }) { Text("OK") } },
                    text = {
                        val view = LocalView.current
                        dialogWindow = (view.parent as? DialogWindowProvider)?.window
                        Text("Dialog")
                    },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun activityWindowIsSecure(): Boolean {
        var secure = false
        composeRule.runOnUiThread { secure = composeRule.activity.window.isSecure() }
        return secure
    }

    @Test
    fun theActivityWindowIsSecureAtOnceWhenEnabled() {
        start()

        assertTrue(activityWindowIsSecure())
    }

    @Test
    fun turningItOffAndOnUpdatesTheWindow() {
        start()

        blocked.value = false
        composeRule.waitForIdle()
        assertFalse(activityWindowIsSecure())

        blocked.value = true
        composeRule.waitForIdle()
        assertTrue(activityWindowIsSecure())
    }

    @Test
    fun aDialogWindowIsSecureToo() {
        start()

        dialogShown = true
        composeRule.waitForIdle()

        assertNotNull("the dialog window was captured", dialogWindow)
        val window = dialogWindow!!
        var secure = false
        composeRule.runOnUiThread { secure = window.isSecure() }
        assertTrue("the dialog's own window inherits FLAG_SECURE", secure)
    }

    @Test
    fun aDialogShownWhileOffIsNotSecure() {
        // Control for the test above: the flag on the dialog comes from the setting.
        blocked.value = false
        start()

        dialogShown = true
        composeRule.waitForIdle()

        val window = dialogWindow!!
        var secure = true
        composeRule.runOnUiThread { secure = window.isSecure() }
        assertFalse(secure)
    }
}
