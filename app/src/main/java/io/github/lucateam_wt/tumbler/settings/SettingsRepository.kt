package io.github.lucateam_wt.tumbler.settings

import kotlinx.coroutines.flow.StateFlow

/**
 * The user's app settings. Holds no secret and nothing about accounts: only display and
 * security preferences. Every setter saves the value and publishes it at once on its flow.
 */
interface SettingsRepository {

    /** The theme choice; updated at once by [setThemeMode]. */
    val themeMode: StateFlow<ThemeMode>

    /** Saves [mode] and publishes it on [themeMode]. */
    fun setThemeMode(mode: ThemeMode)

    /**
     * Whether the app lock is on (default off). Only the app lock (`AppLock`) turns it on, after
     * a successful authentication.
     */
    val appLockEnabled: StateFlow<Boolean>

    fun setAppLockEnabled(enabled: Boolean)

    /** "Lock after": how long the app may stay in the background before it locks (default 1 minute). */
    val lockTimeout: StateFlow<LockTimeout>

    fun setLockTimeout(timeout: LockTimeout)

    /** Whether the window is marked secure (`FLAG_SECURE`): no screenshots, hidden in recent apps (default on). */
    val blockScreenshots: StateFlow<Boolean>

    fun setBlockScreenshots(enabled: Boolean)

    /** Whether a copied code is removed from the clipboard after 30 seconds (default on). */
    val clearCopiedCodes: StateFlow<Boolean>

    fun setClearCopiedCodes(enabled: Boolean)
}
