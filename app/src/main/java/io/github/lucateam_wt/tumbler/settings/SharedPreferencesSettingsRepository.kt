package io.github.lucateam_wt.tumbler.settings

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [SettingsRepository] in one private [SharedPreferences] file ([FILE_NAME]). The file is
 * read once, when this object is made; a change is published at once and written to disk in the
 * background (`apply`; Android finishes pending writes before an activity is stopped). Every value
 * is stored as a fixed string. It holds display and security preferences only, never a secret,
 * and is excluded from cloud backup and device transfer like every other app file
 * (`backup_rules.xml` and `data_extraction_rules.xml` in `res/xml`).
 *
 * A switch that is missing from the file has its default; a stored value this version does not
 * know (a damaged file, or one written by a newer version) is read as the more protective choice:
 * app lock on, screenshots blocked, copied codes cleared ([LockTimeout.fromStoredValue] for
 * "Lock after").
 */
class SharedPreferencesSettingsRepository(private val preferences: SharedPreferences) : SettingsRepository {

    private val theme = MutableStateFlow(ThemeMode.fromStoredValue(preferences.getString(KEY_THEME, null)))
    private val appLock = MutableStateFlow(readSwitch(KEY_APP_LOCK, default = false, unknown = true))
    private val timeout = MutableStateFlow(LockTimeout.fromStoredValue(preferences.getString(KEY_LOCK_TIMEOUT, null)))
    private val screenshots = MutableStateFlow(readSwitch(KEY_BLOCK_SCREENSHOTS, default = true, unknown = true))
    private val clipboard = MutableStateFlow(readSwitch(KEY_CLEAR_COPIED_CODES, default = true, unknown = true))

    override val themeMode: StateFlow<ThemeMode> = theme.asStateFlow()
    override val appLockEnabled: StateFlow<Boolean> = appLock.asStateFlow()
    override val lockTimeout: StateFlow<LockTimeout> = timeout.asStateFlow()
    override val blockScreenshots: StateFlow<Boolean> = screenshots.asStateFlow()
    override val clearCopiedCodes: StateFlow<Boolean> = clipboard.asStateFlow()

    override fun setThemeMode(mode: ThemeMode) {
        preferences.edit { putString(KEY_THEME, mode.storedValue) }
        theme.value = mode
    }

    override fun setAppLockEnabled(enabled: Boolean) = writeSwitch(KEY_APP_LOCK, enabled, appLock)

    override fun setLockTimeout(timeout: LockTimeout) {
        preferences.edit { putString(KEY_LOCK_TIMEOUT, timeout.storedValue) }
        this.timeout.value = timeout
    }

    override fun setBlockScreenshots(enabled: Boolean) = writeSwitch(KEY_BLOCK_SCREENSHOTS, enabled, screenshots)

    override fun setClearCopiedCodes(enabled: Boolean) = writeSwitch(KEY_CLEAR_COPIED_CODES, enabled, clipboard)

    private fun readSwitch(key: String, default: Boolean, unknown: Boolean): Boolean =
        when (preferences.getString(key, null)) {
            null -> default
            ON -> true
            OFF -> false
            else -> unknown
        }

    private fun writeSwitch(key: String, enabled: Boolean, flow: MutableStateFlow<Boolean>) {
        preferences.edit { putString(key, if (enabled) ON else OFF) }
        flow.value = enabled
    }

    companion object {
        /** Name of the settings file in the app's private storage. */
        const val FILE_NAME = "tumbler_settings"

        internal const val KEY_THEME = "theme"
        internal const val KEY_APP_LOCK = "app_lock"
        internal const val KEY_LOCK_TIMEOUT = "lock_after"
        internal const val KEY_BLOCK_SCREENSHOTS = "block_screenshots"
        internal const val KEY_CLEAR_COPIED_CODES = "clear_copied_codes"

        /** The stored values of a switch. */
        internal const val ON = "on"
        internal const val OFF = "off"
    }
}
