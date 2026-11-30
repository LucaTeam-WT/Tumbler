# CLAUDE.md

Guidance for AI coding assistants working in this repository.

## Project

Tumbler – offline TOTP/HOTP authenticator for Android.
Package, namespace and applicationId: `io.github.lucateam_wt.tumbler`. Kotlin + Jetpack Compose + Material 3, MVVM, Hilt, Room, DataStore, CameraX + ML Kit, `androidx.biometric`. minSdk 26.

## Commands

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

Run all three before declaring a task done.

## Rules

- Follow [CONTRIBUTING.md](CONTRIBUTING.md): branch naming, Conventional Commits, small PRs.
- Commit messages keep only the `Co-Authored-By` trailer: no `Claude-Session` trailer and no session URL, in commits or in PR bodies. PR bodies end with the line `🤖 Generated with [Claude Code](https://claude.com/claude-code)` and nothing after it.
- Security rules in CONTRIBUTING.md are hard constraints: never log secrets/OTP codes, no plaintext secret storage, no `INTERNET` permission, no telemetry.
- OTP logic must have unit tests using RFC 4226 / RFC 6238 test vectors.
- UI: Material 3 components and theme tokens only; no hard-coded colors; support dark mode and dynamic color.
- Icons: do not add `material-icons-core` or `-extended`; add a small vector drawable `res/drawable/ic_*.xml` (Material Icons, Apache-2.0, `fillColor` `@android:color/white`, tinted by `Icon`). Decorative icons use `contentDescription = null`; icon-only buttons need a localized one that names the account where there are several.
- User-facing strings go in `res/values/strings.xml` (with Vietnamese in `values-vi/`).
- Prefer the Gradle version catalog (`gradle/libs.versions.toml`) for dependencies.
- Do not commit generated files, `local.properties`, keystores, or IDE settings.
- SECURITY.md describes only what the code does today. Whenever crypto, storage, Room schema, release build or manifest code changes, re-verify every security-relevant claim in SECURITY.md against the source in the same PR, and move items between "implemented" and "planned" accordingly.
- Backup format (`backup/`, specified in [docs/backup-format.md](docs/backup-format.md)): any change to the bytes written or accepted (header, KDF or its defaults and bounds, cipher, payload encoding, limits) bumps the format version (container) or payload version (payload) and adds a new golden file under `app/src/test/resources/backup/`, in the same PR as the matching update to docs/backup-format.md. Never edit or regenerate an existing golden file; its test must keep passing as long as the reader supports that version. The backup code is crypto code, so the SECURITY.md rule above applies to it too.
- Backup format v1 is not frozen until the first release that can write backups; from that release on, any change to the format must bump the format version, keep the golden-file test passing and update docs/backup-format.md in the same PR.
- Keep README.md in sync with the real state of the code. Any PR that adds, changes or removes a feature, dependency, command or folder updates README.md in the same PR: the Features table (✅ implemented and covered by tests, 🚧 partly done with what is missing, ⬜ not started), tech stack, build commands and doc links when they change. Verify by opening the source files, never from memory or from the plan; never mark something ✅ that is not in the code, and remove outdated claims. Update the "target layout" below when the package structure changes.

## Architecture (target layout)

```
io.github.lucateam_wt.tumbler
├── backup/    # encrypted backup file (docs/backup-format.md): scrypt (Bouncy Castle) + AES-256-GCM container, payload codec with limits, export password policy, import duplicate planning (format code is pure JVM); BackupService (export, read + plan, apply in one transaction, typed results) on an AccountBackupStore; created by AppContainer and run by ui/backup
├── data/      # Room, Keystore crypto, repositories
│   ├── crypto/    # AES-GCM SecretCipher impl, Android Keystore key provider; envelope core (docs/storage-format.md, pure Kotlin except the Keystore wrapper): EnvelopeFormat (layouts, associated data, aliases), DataKeyCipher (software AES-256-GCM; seal returns a SealedSecret with its key version), DataKey (wipe waits for use), DataKeyWrapper + Keystore impl, DataKeyStore, DataKeyHolder (one shared unwrap per process, definite failures cached, transient Keystore errors retried, never creates on read; prepareWriteKey outside / writeKey + readyKey inside transactions, never unwrapping there; a new key only on a fresh install or via the confirmed startNewKey; writeKeyStatus never creates), WriteKeyStatus, KeystoreErrors (definite vs transient failures)
│   ├── db/        # Room database (schema v2, DatabaseMigrations, no destructive fallback), AccountEntity (keyVersion, legacySecretBlob), AccountDao, DataKeyEntity + DataKeyDao (insert-only data_keys), summary projection
│   └── repository/ # RoomAccountRepository (seals with the data key), RoomAccountBackupStore (bulk read and transactional writes for backup, waits for the storage gate), StoredSecretReader (opens either format, legacy-copy fallback on a definite data-key failure; prepare before / openerInTransaction inside a transaction), LegacySecretReader (decrypt-only legacy key), SecretMigrator (startup conversion of keyVersion-0 rows: one compare-and-set UPDATE per row, N of M progress), MigratingStorageGate (StorageGate impl: one run per process in an app-lifetime scope), RoomDataKeyStore, entity/domain mappers
├── lock/      # app lock (a UI gate, not bound to a Keystore key): LockPolicy (pure, injected elapsedRealtime clock: locked at a cold start, on a return after "Lock after"), AppLock (process-wide in AppContainer: policy + settings + the prompt it started, one result per prompt, turnOn and turnOff need a success (turnOff none while paused), paused without a screen lock), AppAuthenticator interface (UI tests fake it), BiometricAppAuthenticator (API 30+ BiometricPrompt BIOMETRIC_STRONG or DEVICE_CREDENTIAL, API 26–29 KeyguardManager device credential; made in MainActivity.onCreate)
├── domain/    # OTP generators (TOTP/HOTP), models, use cases
│   ├── crypto/    # SecretCipher interface + exceptions (KeyUnavailableException, KeyTemporarilyUnavailableException: retryable, NewStorageKeyRequiredException: writes refused until a confirmed new key)
│   ├── model/     # OtpAccount, OtpType, AccountSummary, StoredAccount, AccountLimits (label/secret limits on the add path, AccountLimitException)
│   ├── otp/       # Base32, Hotp, Totp, OtpAuthUri parser
│   └── repository/ # AccountRepository, AccountBackupStore and StorageGate (StorageState: Preparing N of M / Ready with WriteAccess) interfaces
├── ui/        # Compose screens, components, theme
│   ├── accounts/  # accounts list as cards (AccountCard: letter avatar, names, grouped code, next code, countdown ring; one merged TalkBack node with a spoken description, hidden child texts, decorative ring; tap copies, a per-card menu button (copy, HOTP next code, delete), a separate HOTP next-code button; long press reserved, no code), top-bar search (in-memory filterAccounts in AccountSearch.kt, never saved; close/Back clears; no-match state), LazyVerticalGrid with GridCells.Adaptive, one shared per-second sweep for every ring (none without a TOTP card); pure helpers: TotpCodes (next code one period ahead, never stored), CodeFormat (grouping, spoken digits), AvatarIdentity (letter, FNV-1a tone index), RingMotion (ring progress, countdown phase); copy through CopiedCodeClearer (clears the same clip after 30 s; SystemCodeClipboard); menu button that opens the navigation drawer; the next TOTP code shows in the last 10 s and is never stored; add screen, AccountListViewModel (reload after an import; reads the list only once the storage gate is ready, again on each new gate outcome), UI state (clockSecond restarts the sweep), StorageViews (migration progress screen, storage-key banner, confirmed new-key dialog)
│   ├── navigation/ # AppDrawer: ModalNavigationDrawer content (Accounts, Backup: Export/Import, Settings, About), DrawerTags, pure drawerAccess(state) (hidden during the migration progress, Import refused while a new storage key is required)
│   ├── settings/  # SettingsScreen (one section per setting; Theme radio group; Security: app lock switch, Lock after, block screenshots, clear copied codes; SecuritySettings + SecuritySettingsActions)
│   ├── lock/      # LockScreen and AppLockGate (only the lock screen is composed while locked; automatic prompt once; Back leaves)
│   ├── about/     # AboutScreen (name, versionName/versionCode from PackageManager, license, source link via ACTION_VIEW), AppVersion helpers
│   ├── backup/    # BackupViewModel (sealed BackupUiState; passwords in memory only, never saved state), password/progress/confirm/message dialogs, import review screen, SAF document wrapper (BackupFile, partial-file delete)
│   ├── theme/     # Material 3 theme (dynamic color, dark mode): Color (ARGB light/dark tokens, avatar palette, WCAG contrast helpers tested on the JVM), Theme (color schemes, LocalAvatarColors), Type (type scale, CodeTextStyles with tabular figures), Shape, Spacing (8 dp grid, 48 dp touch target)
│   ├── SecureWindow.kt  # FLAG_SECURE on the activity window (blockScreenshotsWhile); Compose dialogs inherit it
│   └── TumblerApp.kt  # root composable: file pickers and page outside the lock gate, everything else behind AppLockGate; switches list <-> add / settings / about <-> import review with AnimatedContent (slide + fade, no navigation library), hosts the SAF pickers and backup dialogs
├── settings/  # ThemeMode (System/Light/Dark, stable stored values), LockTimeout (stored values), SettingsRepository interface, SharedPreferencesSettingsRepository (one private file, tumbler_settings; theme and security preferences as fixed strings, unknown values read as the protective choice, never a secret)
├── di/        # AppContainer (manual DI, lazy: repository, backup service, settings repository, app lock, copied-code clearer, storage gate in a process-lifetime scope, one shared DataKeyHolder; view model factories read it; Hilt is not used yet)
├── MainActivity.kt  # FragmentActivity: applies the theme choice and FLAG_SECURE, feeds AppLock with start/stop (not for config changes), mirrors the lock state into Compose state in onStart, window focus for the clipboard check, hosts TumblerApp
└── TumblerApplication.kt  # owns the AppContainer
```
