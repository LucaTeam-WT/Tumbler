package io.github.lucateam_wt.tumbler.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedPreferencesSettingsRepositoryTest {

    private val preferences = FakeSharedPreferences()

    @Test
    fun `a fresh install follows the system theme and writes nothing`() {
        val repository = SharedPreferencesSettingsRepository(preferences)

        assertEquals(ThemeMode.SYSTEM, repository.themeMode.value)
        assertEquals(0, preferences.applies + preferences.commits)
        assertEquals(emptyMap<String, String?>(), preferences.values)
    }

    @Test
    fun `a choice is published at once and stored with apply`() {
        val repository = SharedPreferencesSettingsRepository(preferences)

        repository.setThemeMode(ThemeMode.DARK)

        assertEquals(ThemeMode.DARK, repository.themeMode.value)
        assertEquals("dark", preferences.values[SharedPreferencesSettingsRepository.KEY_THEME])
        assertEquals(1, preferences.applies)
        assertEquals(0, preferences.commits)
    }

    @Test
    fun `every choice survives a restart`() {
        for (mode in ThemeMode.entries) {
            SharedPreferencesSettingsRepository(preferences).setThemeMode(mode)

            // A new repository on the same file is what the next process start sees.
            assertEquals(mode, SharedPreferencesSettingsRepository(preferences).themeMode.value)
        }
    }

    @Test
    fun `the last of several changes wins`() {
        val repository = SharedPreferencesSettingsRepository(preferences)

        repository.setThemeMode(ThemeMode.DARK)
        repository.setThemeMode(ThemeMode.LIGHT)

        assertEquals(ThemeMode.LIGHT, repository.themeMode.value)
        assertEquals(ThemeMode.LIGHT, SharedPreferencesSettingsRepository(preferences).themeMode.value)
    }

    @Test
    fun `an unknown stored value falls back to the system theme`() {
        preferences.values[SharedPreferencesSettingsRepository.KEY_THEME] = "sepia"

        assertEquals(ThemeMode.SYSTEM, SharedPreferencesSettingsRepository(preferences).themeMode.value)
    }

    @Test
    fun `the stored values are fixed strings, not enum names`() {
        // Changing one of these would silently reset users' choices to System.
        assertEquals(listOf("system", "light", "dark"), ThemeMode.entries.map { it.storedValue })
        assertEquals("tumbler_settings", SharedPreferencesSettingsRepository.FILE_NAME)
        assertEquals("theme", SharedPreferencesSettingsRepository.KEY_THEME)
    }

    @Test
    fun `a fresh install has the security defaults and writes nothing`() {
        val repository = SharedPreferencesSettingsRepository(preferences)

        assertFalse(repository.appLockEnabled.value)
        assertEquals(LockTimeout.MINUTE_1, repository.lockTimeout.value)
        assertTrue(repository.blockScreenshots.value)
        assertTrue(repository.clearCopiedCodes.value)
        assertEquals(0, preferences.applies + preferences.commits)
        assertEquals(emptyMap<String, String?>(), preferences.values)
    }

    @Test
    fun `each switch is published at once, stored as on or off with apply, and survives a restart`() {
        val switches = listOf(
            Triple(SharedPreferencesSettingsRepository.KEY_APP_LOCK, SettingsRepository::setAppLockEnabled, SettingsRepository::appLockEnabled),
            Triple(SharedPreferencesSettingsRepository.KEY_BLOCK_SCREENSHOTS, SettingsRepository::setBlockScreenshots, SettingsRepository::blockScreenshots),
            Triple(SharedPreferencesSettingsRepository.KEY_CLEAR_COPIED_CODES, SettingsRepository::setClearCopiedCodes, SettingsRepository::clearCopiedCodes),
        )
        for ((key, set, get) in switches) {
            for (value in listOf(true, false, true)) {
                val repository = SharedPreferencesSettingsRepository(preferences)
                val applies = preferences.applies

                set(repository, value)

                assertEquals(key, value, get(repository).value)
                assertEquals(key, if (value) "on" else "off", preferences.values[key])
                assertEquals(key, applies + 1, preferences.applies)
                assertEquals(key, value, get(SharedPreferencesSettingsRepository(preferences)).value)
            }
        }
        assertEquals(0, preferences.commits)
    }

    @Test
    fun `every lock timeout is stored as its fixed value and survives a restart`() {
        for (timeout in LockTimeout.entries) {
            SharedPreferencesSettingsRepository(preferences).setLockTimeout(timeout)

            assertEquals(timeout.storedValue, preferences.values[SharedPreferencesSettingsRepository.KEY_LOCK_TIMEOUT])
            assertEquals(timeout, SharedPreferencesSettingsRepository(preferences).lockTimeout.value)
        }
        assertEquals(LockTimeout.entries.size, preferences.applies)
    }

    @Test
    fun `security settings and the theme are independent`() {
        val repository = SharedPreferencesSettingsRepository(preferences)

        repository.setAppLockEnabled(true)
        repository.setThemeMode(ThemeMode.DARK)

        assertEquals(ThemeMode.DARK, repository.themeMode.value)
        assertTrue(repository.appLockEnabled.value)
        assertEquals(LockTimeout.MINUTE_1, repository.lockTimeout.value)
        assertTrue(repository.blockScreenshots.value)
        assertTrue(repository.clearCopiedCodes.value)
    }

    @Test
    fun `unknown stored security values are read as the protective choice`() {
        preferences.values[SharedPreferencesSettingsRepository.KEY_APP_LOCK] = "maybe"
        preferences.values[SharedPreferencesSettingsRepository.KEY_LOCK_TIMEOUT] = "10m"
        preferences.values[SharedPreferencesSettingsRepository.KEY_BLOCK_SCREENSHOTS] = "true"
        preferences.values[SharedPreferencesSettingsRepository.KEY_CLEAR_COPIED_CODES] = ""

        val repository = SharedPreferencesSettingsRepository(preferences)

        assertTrue(repository.appLockEnabled.value)
        assertEquals(LockTimeout.IMMEDIATELY, repository.lockTimeout.value)
        assertTrue(repository.blockScreenshots.value)
        assertTrue(repository.clearCopiedCodes.value)
    }

    @Test
    fun `the security keys and stored values are fixed strings`() {
        // Changing one of these would silently reset users' choices.
        assertEquals("app_lock", SharedPreferencesSettingsRepository.KEY_APP_LOCK)
        assertEquals("lock_after", SharedPreferencesSettingsRepository.KEY_LOCK_TIMEOUT)
        assertEquals("block_screenshots", SharedPreferencesSettingsRepository.KEY_BLOCK_SCREENSHOTS)
        assertEquals("clear_copied_codes", SharedPreferencesSettingsRepository.KEY_CLEAR_COPIED_CODES)
        assertEquals(listOf("immediately", "30s", "1m", "5m"), LockTimeout.entries.map { it.storedValue })
        assertEquals("on", SharedPreferencesSettingsRepository.ON)
        assertEquals("off", SharedPreferencesSettingsRepository.OFF)
    }

    @Test
    fun `a missing lock timeout is one minute and an unknown one is immediately`() {
        assertEquals(LockTimeout.MINUTE_1, LockTimeout.fromStoredValue(null))
        assertEquals(LockTimeout.IMMEDIATELY, LockTimeout.fromStoredValue("1h"))
        for (timeout in LockTimeout.entries) assertEquals(timeout, LockTimeout.fromStoredValue(timeout.storedValue))
    }
}
