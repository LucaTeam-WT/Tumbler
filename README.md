# Tumbler: 2FA authenticator

Tumbler is a privacy-first, offline two-factor authentication (TOTP/HOTP) app for Android.

![CI](https://github.com/LucaTeam-WT/Tumbler/actions/workflows/ci.yml/badge.svg)


## Features

Status legend: ✅ implemented and covered by tests · 🚧 partly done · ⬜ not started

| Area | Feature | Status |
|---|---|---|
| Core | TOTP (RFC 6238), SHA-1/256/512, 6–8 digits | ✅ engine and the view model's live codes (countdown, period boundary) covered by JVM tests with RFC vectors |
| Core | HOTP (RFC 4226) | ✅ engine and "next code" covered by JVM tests with RFC vectors. "Next code" is one database transaction on the stored account: it makes the code for the stored counter and stores the next counter (only if the row is unchanged), so the code never comes from the list's cached copy and overlapping taps get consecutive counters; its device tests passed on one Android 17 phone. Known limit: an account whose counter is `Long.MAX_VALUE` (an `otpauth://` link can set it; importing it works) cannot make another code, because the counter cannot be advanced. Its row shows a short "counter limit reached" message instead of a code and the stored counter is not changed. The Compose test for that row passed on the same phone. A "next code" cut short when the screen's view model is cleared (for example the activity finishes) may have stored the next counter without showing its code, which is harmless for HOTP |
| Core | Parse `otpauth://` URIs (Key URI Format) | ✅ rejects an issuer or account name above 1024 UTF-8 bytes or with an unpaired surrogate and a secret above 1024 bytes (the backup's limits, so every added account can be exported); the add screen says when a link's label or secret is too long for a backup, and shows every other bad link as an invalid link |
| Core | Accounts stored locally (Room database, secret encrypted per account) | ✅ wired into the app through `AppContainer` |
| Core | Accounts list: icon-only "+" add button (floating action button named "Add account" for TalkBack), compact rows with live codes and countdown, tap to copy, long-press menu (copy, next code, delete with confirmation), TalkBack custom actions, a menu button at the start of the top bar (named "Open navigation menu" for TalkBack) that opens the navigation drawer (below); a TOTP row also shows the next code in the last 10 seconds of a step (half the period for periods of 20 s or less), computed on every tick and never stored, not copyable; the current code is always vertically centered and the next-code line animates in (fade, expand, slide up; 400 ms) and out (fade, shrink, slide up; 300 ms) and follows the system animation scale | ✅ view model (including the next-code window and the storage states) covered by JVM tests; the Compose UI tests (compact rows, long-press menu, next code) and the new `StorageScreenTest` passed on one Android 17 phone (debug build) in a 131-test run of the whole instrumented suite |
| Core | Add account by pasting an `otpauth://` link | ✅ view model (including storage errors, the storage-key refusal and double submit) covered by JVM tests; the Compose UI tests passed on one Android 17 phone (debug build) in a 131-test run of the whole instrumented suite |
| Core | Add account via QR scanner | ⬜ |
| Core | Add account via manual secret entry | ⬜ |
| Security | Secrets encrypted with Android Keystore | ✅ every secret is protected by non-exportable Keystore keys: sealed with a Keystore-wrapped data key (below); rows written by earlier versions used AES-GCM under a Keystore key directly, bound to the account id, and are converted at startup |
| Security | Envelope encryption (one Keystore-wrapped data key, secrets sealed in software; [docs/storage-format.md](docs/storage-format.md)) | 🚧 live: adding and importing seal secrets with the data key (AES-256-GCM, random nonce, purpose, key version and account id as associated data); at the first start the existing accounts are converted one by one (one compare-and-set update each, resumable after a kill, the old ciphertext kept for one release) while the screen shows "N of M" and the list, the add button and the backup wait; reads fall back to the kept old ciphertext when a data key is lost; a lost or unusable storage key shows a banner with the number of unreadable accounts and a confirmed "Start a new storage key" (adding and importing are refused until then; unreadable accounts are never deleted); temporary Keystore errors offer "Try again" and never start a new key; no Keystore call inside a database transaction. Covered by JVM tests (AES-256-GCM known answers, tampering, every key state, the migration with kills, races and lost keys, the startup gate, the list's banners and progress, a count of Keystore calls per transaction), and by instrumented tests that passed on one Android 17 phone (StrongBox, debug build) in a 131-test run of the whole suite with no failures and none skipped (WAL and `TRUNCATE`, a real Room transaction, the conversion SQL, kill and resume, the legacy-copy fallback, a lost wrapping key, and the Compose `StorageScreenTest`). An upgrade over an existing install was tried once on that phone (11 accounts from `main`): the progress screen showed ("0 of 11", then "7 of 11"), then the list with every account; the TOTP codes shown for the visible accounts (7 accounts, all sharing one test secret) were all equal and matched an independent computation, the code of the HOTP account with the RFC 4226 test secret matched the RFC values (counter 4 after the upgrade, then 5) and its counter was kept, and later cold starts no longer showed the progress screen. Startup time was measured on one phone only (Android 17, StrongBox, debug build, 11 accounts; every figure includes roughly 2–3 s of tool overhead, so compare builds, not app-only times): 8.1–8.3 s with the previous build's Keystore decryption per account, 3.2–3.6 s after the migration, and 8.5 s for the one-time first launch with the migration (details in [SECURITY.md](SECURITY.md)). Missing: the other HOTP account (counter set to the maximum) checked after the upgrade, a release (R8) build and an upgrade on it, other devices and Android versions, the progress screen and banner at font scale 1.3 and with TalkBack, a manual kill during the migration on real data (the instrumented kill-and-resume test passes), the new-key flow done by hand on a device (the instrumented lost-key test passes), and removing the old ciphertext and legacy key in a later release. The schema change is one-way: an older build installed over this one cannot open the database (downgrade not supported; export a backup first) |
| Security | Biometric / device-credential app lock (Settings → Security; off by default): turning it on or off needs one successful prompt (a cancelled or failed prompt leaves the switch as it was), except that it turns off without a prompt while the device has no screen lock; locked at every cold start (also after process death) and on a return after "Lock after" (Immediately, 30 s, 1 min default, 5 min; measured with `elapsedRealtime` from when the app went to the background); while locked only the lock screen is composed (no account name, issuer or code in the UI or the semantics tree), the system prompt shows by itself once and again with Unlock after a cancel or error, Back moves the app to the background; API 30+ `BiometricPrompt` with `BIOMETRIC_STRONG` or `DEVICE_CREDENTIAL`, API 26–29 the device credential only (`KeyguardManager`); paused with a notice (never a lockout) when the device has no screen lock. A UI gate, not bound to a Keystore key ([SECURITY.md](SECURITY.md#app-lock)) | 🚧 `LockPolicy` (18 tests: every transition, the exact limits, a clock going backwards), `AppLock` (37 tests: prompts, results, turning on and off with and without a screen lock, paused) and the settings covered by JVM tests. The Compose tests (`LockScreenTest`, 13 tests: cold start with a fake prompt, nothing of the account in the semantics tree while locked, unlock, cancel, failure, paused, Back, a timed-out return, the migration and new-key states under the lock, font scale 1.3; `SecuritySettingsTest`, 11 tests: the switch needs a successful prompt to turn on and to turn off, none to turn off while paused) compile but have **not run on a device yet**. Not tried on a device: the real prompt and confirm-credential screens, the API 26–29 path, rotation during the prompt, the timeouts, removing the device lock, TalkBack |
| Security | `FLAG_SECURE`, hidden codes by default, clipboard auto-clear | 🚧 "Block screenshots and hide in recent apps" (on by default) sets `FLAG_SECURE` on the window before the first frame; Compose dialogs and menus inherit it. "Clear copied codes" (on by default) removes a copied code from the clipboard after 30 seconds only if the clipboard still holds that same clip (label and system timestamp, then the text; another app's clip is never read), later if the app was in the background on Android 10+; the clip stays marked sensitive on Android 13+. The clipboard logic is covered by JVM tests; `SecureWindowTest` (activity window and a dialog window) compiles but has **not run on a device yet**; neither was tried on a device. Missing: hidden codes (codes are always visible while the app is open) |
| Backup | Encrypted export / import (AES-256-GCM + scrypt) | 🚧 in the accounts screen's navigation drawer (Backup: Export backup, Import backup). Export asks for a password twice (12 to 1024 characters) and saves one encrypted `.lucabkup` file where you choose (system file picker, no storage permission). Import opens such a file, shows how many accounts are new and each conflict with only the choices that are safe for it (Skip, Keep both, Replace; Skip is the default), and writes everything in one database transaction after a final confirmation. The format is specified in [docs/backup-format.md](docs/backup-format.md); the password is never stored, and a wrong password and a damaged file give the same message by design. The chosen file is opened for writing only once the encrypted backup is ready, so an export that fails before then leaves it unchanged; a write that fails halfway deletes the incomplete file. Covered by JVM tests: the format (RFC 7914 scrypt vectors, a golden file, tamper, truncation and bounded-read tests, seeded fuzz tests of the reader and the payload decoder), the service and its transaction with fakes, and the screens' view model (password rules, every result, partial-file deletion, the wiping of passwords and secrets on every path). The Compose UI tests and the device tests (round trips with Room and the Keystore at the default scrypt parameters, password normalization, 1000 accounts, "next code" during an import) passed on one Android 17 phone: after three test fixes and the following review fixes, the whole suite ran there with 111 tests and no failures, and with the data key it ran again there with 131 tests, no failures and none skipped. After the upgrade to the data key, importing a backup of the same 11 accounts by hand skipped 10 and showed 1 conflict (the HOTP account, counter 5 on the device and 4 in the backup); Replace kept the larger counter, so the next code was the counter-5 value. Before the data key, each account cost one Keystore operation of about 0.33 s on that phone (StrongBox), so export and import took seconds per ten accounts (about 5.5 minutes each for 1000; measurements in docs/backup-format.md); with the data key they no longer cost a Keystore operation per account, which has not been measured on a device yet. The backup waits until the startup conversion of stored secrets has ended. Known limit: the 1000-account cap is checked only on export, so an import can take a device over 1000 accounts, after which every export fails with a clear message (nothing is lost). Missing: an export/import round trip on a release build, and export and import with the data key measured on a device |
| Backup | Import from Google Authenticator (`otpauth-migration://`) | ⬜ |
| UX | Material 3, dynamic color, dark mode, search, labels | 🚧 accounts list, add, Settings and About screens with icons, dynamic color and dark mode (System, Light or Dark, chosen in Settings); no search or labels |
| UX | Navigation drawer (Material 3 `ModalNavigationDrawer`; replaces the three-dots menu): the menu button or a swipe from the start edge opens it; Back, a tap on the scrim, a swipe or an entry closes it. Content: the app name, Accounts (the current screen, shown as selected), Backup (Export backup, Import backup), Settings, About. While the startup migration shows "N of M" there is no menu button and no swipe (an open drawer closes); while a new storage key is required the drawer works and Import shows the existing refusal message. One pure function (`drawerAccess`) decides this | 🚧 `drawerAccess` covered by JVM tests for every storage gate state (also through the accounts view model). Compose tests (`NavigationDrawerTest`: opening and closing by tap, swipe and Back, roles and selected state, the migration and new-key states, font scale 1.3; and `StorageScreenTest` and `BackupScreensTest`, changed to open the drawer instead of the old menu) compile but have **not run on a device yet**; not tried by hand, and not checked with TalkBack |
| UX | Settings: Theme (System default, Light, Dark), saved in one private `SharedPreferences` file and applied at once to every screen and dialog and to the system bar icons; Security (App lock, Lock after leaving the app, Block screenshots and hide in recent apps, Clear copied codes), stored in the same file as fixed strings | 🚧 the settings repository (fresh install, every choice surviving a new instance, unknown values, the security defaults and their fixed stored values) and the theme choice covered by JVM tests. The Compose `SettingsScreenTest` (radio group, the choice applied at once, Back, font scale 1.3) and `SecuritySettingsTest` compile but have **not run on a device yet**; that the choices survive killing the app has not been tried on a device |
| UX | About: app name, versionName and versionCode (from `PackageManager`), license (GPL-3.0-or-later), and the source code link opened in another app with `ACTION_VIEW` (no permission; a short message if no app can open it) | 🚧 the Compose `AboutScreenTest` compiles but has **not run on a device yet**; opening the link has not been tried on a device |
| UX | Motion polish: rows animate on add, delete and reorder (`animateItem`, 200–300 ms); the accounts list and the add screen switch with a short horizontal slide and fade; the countdown ring sweeps continuously within each second and fades to the error color in the last 5 s; the empty state and the list crossfade. All follow the system animation scale (off means no motion) | 🚧 ring snap/sweep logic covered by JVM tests; the Compose UI tests for row removal and the empty/list switch passed on one Android 17 phone; the screen transition has no automated test |

## Tech stack

Current (in the build files today):

- Kotlin, Jetpack Compose (BOM), Material 3
- AndroidX `core-ktx`, `activity-compose`, `lifecycle-runtime-ktx`, `lifecycle-viewmodel-compose`
- Manual dependency injection: `AppContainer`, created lazily by `TumblerApplication`, so the database and Keystore are not opened at app start (no Hilt yet).
- MVVM: `AccountListViewModel` (`ViewModel` + `StateFlow`, obtained with `lifecycle-viewmodel-compose`) keeps each TOTP account's code generator (with its copy of the secret) in memory and produces live TOTP codes; HOTP rows keep no secret, and their codes come from the repository's "next code" transaction. `BackupViewModel` runs export and import as a sealed state machine and keeps the backup passwords in memory only (never in saved state). Screens (accounts list, add, Settings, About, import review) are switched with simple saved state in `TumblerApp`; there is no navigation library. The navigation drawer is Material 3's `ModalNavigationDrawer` (no extra dependency).
- System file pickers through `activity-compose`'s `ActivityResultContracts.CreateDocument` and `OpenDocument` (Storage Access Framework, no storage permission)
- Icons are seventeen small vector drawables in `res/drawable` (`ic_*.xml`, from Material Icons, Apache-2.0; the two `ic_launcher_*` files are the app icon); there is no `material-icons` dependency
- App lock: `androidx.biometric` 1.1.0 (`BiometricPrompt`, `BiometricManager`; the latest stable release) behind the `AppAuthenticator` interface, and the `USE_BIOMETRIC` permission. `MainActivity` is a `FragmentActivity` because `BiometricPrompt` needs one. The build raises the transitive `fragment` module to 1.8.9 with a version constraint (1.2.5, which biometric asks for, rejects activity-result request codes)
- Settings: one private `SharedPreferences` file (`tumbler_settings`) behind the `SettingsRepository` interface, created in `AppContainer`; no DataStore
- `collectAsStateWithLifecycle` comes from `lifecycle-runtime-compose`, which is already on the classpath through the Compose and activity libraries (not declared directly)
- Room 2.8.5 (`room-runtime`, `room-ktx`, `room-compiler` via KSP 2.3.14). Schemas are exported to `app/schemas` and committed. The backup import writes in one `withTransaction` block, which Room 2.8.5 ships in `room-runtime` (its `room-runtime-android` artifact); `room-ktx` is still declared but in 2.8.5 contains no classes.
- Kotlin coroutines `Flow` (transitive through AndroidX, not declared directly)
- Bouncy Castle `bcprov-jdk18on` 1.87, used only for scrypt (`SCrypt.generate`) in the backup format; the Bouncy Castle JCA provider is not registered. R8 keeps only what scrypt reaches (19 Bouncy Castle classes in the release mapping, with `SCrypt` itself inlined into the app's code) and needs no keep rules for it
- Tests: JUnit 4 and `kotlinx-coroutines-test` (unit); AndroidX Test, Espresso, Compose UI test, `room-testing` (instrumented). The database is at version 2 with one migration (1→2, in `DatabaseMigrations`, no destructive fallback); `DatabaseMigrationsTest` checks its SQL against the committed schemas on the JVM, and `MigrationTest` migrates a version 1 file and validates it with Room on a device (passed on one Android 17 phone in a 131-test run of the whole instrumented suite). The migration is one-way: there is no 2→1 migration, so installing an older build over this one fails to open the database; downgrading is not supported, export a backup first.
- minSdk 26, targetSdk / compileSdk 37, Java 11

Planned (not added yet):

- Hilt, navigation library
- DataStore
- CameraX + ML Kit barcode scanning

## Security

Tumbler is **beta** and **not audited**: do not keep accounts in it whose loss would be
critical. Secrets are sealed with a data key that is stored only wrapped by a
non-exportable Android Keystore key (once unwrapped, it stays in the app's memory while
the app runs; see [SECURITY.md](SECURITY.md)); the app has no
`INTERNET` permission and no telemetry. An optional app lock (Settings → Security) asks for
the device's screen lock or a strong biometric; it is a UI gate, not encryption, and pauses
on a device without a screen lock. Screenshots are blocked by default. **System backups are disabled by design**
(`allowBackup="false"` plus data extraction rules that exclude cloud backup and device
transfer), so accounts move to a new phone only through the app's encrypted export: one
file, protected by a password you choose (at least 12 characters; scrypt and AES-256-GCM),
that is only as strong as that password. The password is not stored and cannot be
recovered, and the file stays wherever you save it, so keeping it safe is up to you. See
[SECURITY.md](SECURITY.md) for the threat model, limitations and how to report a
vulnerability.

CodeQL analysis runs on pushes to `main`, on pull requests and weekly.

The release build uses R8 minification and resource shrinking
(`app/proguard-rules.pro`); no signing configuration is committed.

## Getting started

Requirements: Android Studio (stable), JDK 21 (bundled JBR is fine), Android SDK with the latest platform.

```bash
git clone https://github.com/LucaTeam-WT/Tumbler.git
cd Tumbler
./gradlew assembleDebug      # build
./gradlew testDebugUnitTest  # unit tests
./gradlew lintDebug          # Android lint
```

Or open the folder in Android Studio and press Run.

> **Note:** the application id changed from `com.phucho0237.lucaauth` to `io.github.lucateam_wt.tumbler` before the first release. An older LucaAuth install is a different app and must be uninstalled by hand; it shares no data with Tumbler.

## Project docs

- [CONTRIBUTING.md](CONTRIBUTING.md) – branching, commits, PR rules
- [SECURITY.md](SECURITY.md) – threat model, known limitations and how to report vulnerabilities
- [docs/storage-format.md](docs/storage-format.md) – byte-level specification of how secrets are stored in the database (both formats, data keys, key states) and what is active today
- [docs/backup-format.md](docs/backup-format.md) – byte-level specification of the encrypted backup file, the export/import service and screens, and what is still to do
- [CLAUDE.md](CLAUDE.md) – guidance for AI coding assistants working in this repo

## License

Tumbler is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version (GPL-3.0-or-later). It is distributed without any warranty. See [LICENSE](LICENSE) for the full text.

Copyright (C) 2026 phucho0237
