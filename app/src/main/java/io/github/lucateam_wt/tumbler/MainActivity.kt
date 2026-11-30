package io.github.lucateam_wt.tumbler

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.lucateam_wt.tumbler.lock.AppLock
import io.github.lucateam_wt.tumbler.lock.BiometricAppAuthenticator
import io.github.lucateam_wt.tumbler.lock.LockState
import io.github.lucateam_wt.tumbler.ui.TumblerApp
import io.github.lucateam_wt.tumbler.ui.blockScreenshotsWhile
import io.github.lucateam_wt.tumbler.ui.accounts.AccountListViewModel
import io.github.lucateam_wt.tumbler.ui.accounts.CopiedCodeClearer
import io.github.lucateam_wt.tumbler.ui.backup.BackupViewModel
import io.github.lucateam_wt.tumbler.ui.settings.SecuritySettings
import io.github.lucateam_wt.tumbler.ui.settings.SecuritySettingsActions
import io.github.lucateam_wt.tumbler.ui.theme.TumblerTheme
import kotlinx.coroutines.launch

/**
 * The app's only activity. A [FragmentActivity] because `BiometricPrompt` needs one. It feeds
 * the process-wide [AppLock] with its start and stop (not for a configuration change), and
 * makes the activity's [BiometricAppAuthenticator] in [onCreate], before the activity starts, so
 * a prompt that is showing during a rotation still reports its result.
 */
class MainActivity : FragmentActivity() {

    private lateinit var appLock: AppLock
    private lateinit var authenticator: BiometricAppAuthenticator
    private lateinit var copiedCodes: CopiedCodeClearer

    /**
     * [AppLock.state] as Compose state. [onStart] writes it synchronously, so the first frame
     * after a return from the background already draws the lock screen when the lock engaged.
     */
    private val lockState = mutableStateOf<LockState>(LockState.Unlocked)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as TumblerApplication).container
        val settings = container.settingsRepository
        // Before the first frame, so no screenshot or recents thumbnail of the app is ever taken unprotected.
        blockScreenshotsWhile(settings.blockScreenshots)
        appLock = container.appLock
        copiedCodes = container.copiedCodes
        authenticator = BiometricAppAuthenticator(this, appLock::onAuthenticationResult)
        appLock.attach(authenticator)
        lockState.value = appLock.state.value
        // For the activity's whole life, also while stopped: results arrive then too.
        lifecycleScope.launch { appLock.state.collect { lockState.value = it } }
        val securityActions = SecuritySettingsActions(
            // On and off ask for one successful prompt first (off needs none without a screen
            // lock); the switch follows the saved setting.
            onAppLockChange = { on -> if (on) appLock.turnOn() else appLock.turnOff() },
            onLockTimeoutChange = settings::setLockTimeout,
            onBlockScreenshotsChange = settings::setBlockScreenshots,
            onClearCopiedCodesChange = settings::setClearCopiedCodes,
        )
        setContent {
            val security = SecuritySettings(
                appLockEnabled = settings.appLockEnabled.collectAsStateWithLifecycle().value,
                authenticationAvailable = appLock.authenticationAvailable.collectAsStateWithLifecycle().value,
                lockTimeout = settings.lockTimeout.collectAsStateWithLifecycle().value,
                blockScreenshots = settings.blockScreenshots.collectAsStateWithLifecycle().value,
                clearCopiedCodes = settings.clearCopiedCodes.collectAsStateWithLifecycle().value,
            )
            // The theme choice from Settings applies to every screen and dialog at once.
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val darkTheme = themeMode.useDarkTheme(isSystemInDarkTheme())
            SystemBarsAppearance(darkTheme)
            TumblerTheme(darkTheme = darkTheme) {
                TumblerApp(
                    viewModel = viewModel(factory = AccountListViewModel.Factory),
                    backupViewModel = viewModel(factory = BackupViewModel.Factory),
                    lockState = lockState.value,
                    appLock = appLock,
                    // Back on the lock screen leaves the app without revealing it.
                    onLeaveLocked = { moveTaskToBack(true) },
                    onCopyCode = copiedCodes::copy,
                    themeMode = themeMode,
                    onThemeModeChange = settings::setThemeMode,
                    security = security,
                    securityActions = securityActions,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        appLock.onForeground()
        lockState.value = appLock.state.value
    }

    override fun onStop() {
        super.onStop()
        // A rotation stops and recreates the activity; the app did not leave the screen.
        if (!isChangingConfigurations) appLock.onBackground()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // From Android 10 the clipboard can be read only with focus: an overdue removal runs now.
        copiedCodes.onFocusChanged(hasFocus)
    }

    override fun onDestroy() {
        appLock.detach(authenticator)
        super.onDestroy()
    }

    /**
     * Light or dark status and navigation bar icons to match the app's theme, which may differ
     * from the system's (`enableEdgeToEdge` follows the system).
     */
    @Composable
    private fun SystemBarsAppearance(darkTheme: Boolean) {
        val view = LocalView.current
        SideEffect {
            WindowCompat.getInsetsController(window, view).run {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
}
