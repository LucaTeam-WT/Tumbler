package io.github.lucateam_wt.tumbler.di

import android.content.Context
import android.os.SystemClock
import io.github.lucateam_wt.tumbler.backup.BackupService
import io.github.lucateam_wt.tumbler.data.crypto.AesGcmSecretCipher
import io.github.lucateam_wt.tumbler.data.crypto.AndroidKeystoreKeyProvider
import io.github.lucateam_wt.tumbler.data.crypto.DataKeyHolder
import io.github.lucateam_wt.tumbler.data.crypto.keystoreDataKeyWrapper
import io.github.lucateam_wt.tumbler.data.db.TumblerDatabase
import io.github.lucateam_wt.tumbler.data.repository.MigratingStorageGate
import io.github.lucateam_wt.tumbler.data.repository.RoomAccountBackupStore
import io.github.lucateam_wt.tumbler.data.repository.RoomAccountRepository
import io.github.lucateam_wt.tumbler.data.repository.RoomDataKeyStore
import io.github.lucateam_wt.tumbler.data.repository.SecretMigrator
import io.github.lucateam_wt.tumbler.data.repository.legacySecretReader
import io.github.lucateam_wt.tumbler.domain.crypto.SecretCipher
import io.github.lucateam_wt.tumbler.domain.repository.AccountRepository
import io.github.lucateam_wt.tumbler.domain.repository.StorageGate
import io.github.lucateam_wt.tumbler.lock.AppLock
import io.github.lucateam_wt.tumbler.settings.SettingsRepository
import io.github.lucateam_wt.tumbler.settings.SharedPreferencesSettingsRepository
import io.github.lucateam_wt.tumbler.ui.accounts.CopiedCodeClearer
import io.github.lucateam_wt.tumbler.ui.accounts.SystemCodeClipboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Manual dependency graph of the app; every object is created on first use. */
class AppContainer(private val context: Context) {

    private val database: TumblerDatabase by lazy { TumblerDatabase.getInstance(context) }

    /** Lives as long as the process: work that must not stop with a screen (the storage migration). */
    private val processScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The legacy Keystore key; only used to decrypt rows (and legacy copies) written before the data key. */
    private val secretCipher: SecretCipher by lazy { AesGcmSecretCipher(AndroidKeystoreKeyProvider()) }

    /**
     * The process's data keys, shared by every reader and writer so each is unwrapped at most once
     * per process. New secrets are sealed with the newest one.
     */
    private val dataKeys: DataKeyHolder by lazy {
        DataKeyHolder(RoomDataKeyStore(database), ::keystoreDataKeyWrapper)
    }

    val accountRepository: AccountRepository by lazy {
        RoomAccountRepository(database, secretCipher, dataKeys)
    }

    /**
     * Converts legacy rows to the data key at startup (`docs/storage-format.md`) and tells whether
     * new secrets can be saved. The accounts list and the backup wait for it.
     */
    val storageGate: StorageGate by lazy {
        MigratingStorageGate(
            SecretMigrator(database.accountDao(), legacySecretReader(secretCipher), dataKeys),
            dataKeys,
            processScope,
        )
    }

    /**
     * The user's settings (the theme), in a private SharedPreferences file. Independent of the
     * database and the Keystore: reading it opens neither.
     */
    val settingsRepository: SettingsRepository by lazy {
        SharedPreferencesSettingsRepository(
            context.getSharedPreferences(SharedPreferencesSettingsRepository.FILE_NAME, Context.MODE_PRIVATE),
        )
    }

    /**
     * The app lock for the process: a new process (cold start, or after process death) starts
     * locked when the lock is on. Measures time in the background with `elapsedRealtime`.
     */
    val appLock: AppLock by lazy { AppLock(settingsRepository, SystemClock::elapsedRealtime) }

    /** The main thread, for as long as the process runs: the removal of a copied code. */
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * Copies codes and removes a copied code from the clipboard after 30 seconds while "Clear
     * copied codes" is on (only if the clipboard still holds that clip).
     */
    internal val copiedCodes: CopiedCodeClearer by lazy {
        CopiedCodeClearer(
            SystemCodeClipboard(context),
            enabled = { settingsRepository.clearCopiedCodes.value },
            clock = SystemClock::elapsedRealtime,
            scope = mainScope,
        )
    }

    /** Backup export and import, used by the backup screens through `BackupViewModel`. */
    internal val backupService: BackupService by lazy {
        BackupService(RoomAccountBackupStore(database, secretCipher, dataKeys, beforeAccess = { storageGate.awaitReady() }))
    }
}
