package io.github.lucateam_wt.tumbler.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.lucateam_wt.tumbler.lock.AppLock
import io.github.lucateam_wt.tumbler.lock.LockState
import io.github.lucateam_wt.tumbler.settings.ThemeMode
import io.github.lucateam_wt.tumbler.ui.about.AboutScreen
import io.github.lucateam_wt.tumbler.ui.about.SOURCE_CODE_URL
import io.github.lucateam_wt.tumbler.ui.about.appVersion
import io.github.lucateam_wt.tumbler.ui.about.openLink
import io.github.lucateam_wt.tumbler.ui.accounts.AccountListScreen
import io.github.lucateam_wt.tumbler.ui.accounts.AccountListViewModel
import io.github.lucateam_wt.tumbler.ui.accounts.AddAccountScreen
import io.github.lucateam_wt.tumbler.ui.backup.BACKUP_MIME_TYPE
import io.github.lucateam_wt.tumbler.ui.backup.BackupDialogHost
import io.github.lucateam_wt.tumbler.ui.backup.BackupUiState
import io.github.lucateam_wt.tumbler.ui.backup.BackupViewModel
import io.github.lucateam_wt.tumbler.ui.backup.DocumentBackupFile
import io.github.lucateam_wt.tumbler.ui.backup.ImportReviewScreen
import io.github.lucateam_wt.tumbler.ui.backup.PlanReview
import io.github.lucateam_wt.tumbler.ui.backup.ReviewNotice
import io.github.lucateam_wt.tumbler.ui.backup.suggestedBackupFileName
import io.github.lucateam_wt.tumbler.ui.lock.AppLockGate
import io.github.lucateam_wt.tumbler.ui.settings.SecuritySettings
import io.github.lucateam_wt.tumbler.ui.settings.SecuritySettingsActions
import io.github.lucateam_wt.tumbler.ui.settings.SettingsScreen
import java.time.LocalDate

/** Duration of the slide and fade between two screens (list, add, settings, about, import review). */
private const val SCREEN_TRANSITION_MILLIS = 300

/** The incoming and outgoing screens move by this fraction of the screen width. */
private const val SCREEN_SLIDE_FRACTION = 4

/**
 * Forward (away from the list): the new screen enters from the end while the old one shifts a
 * little toward the start and fades. Back: the reverse. The direction follows the layout direction.
 */
internal fun screenTransition(forward: Boolean, layoutDirection: LayoutDirection): ContentTransform {
    val towardEnd = if (layoutDirection == LayoutDirection.Ltr) 1 else -1
    val enterFrom = if (forward) towardEnd else -towardEnd
    val spec = tween<Float>(SCREEN_TRANSITION_MILLIS, easing = FastOutSlowInEasing)
    val offsetSpec = tween<IntOffset>(SCREEN_TRANSITION_MILLIS, easing = FastOutSlowInEasing)
    val enter = slideInHorizontally(offsetSpec) { enterFrom * it / SCREEN_SLIDE_FRACTION } + fadeIn(spec)
    val exit = slideOutHorizontally(offsetSpec) { -enterFrom * it / SCREEN_SLIDE_FRACTION } + fadeOut(spec)
    return ContentTransform(enter, exit, sizeTransform = null)
}

/** The screens of the app, in the order the transitions go "forward". */
private enum class Screen { LIST, ADD, SETTINGS, ABOUT, IMPORT_REVIEW }

/** What the root shows: the screen, and for the import review its content. */
private data class ShownScreen(val screen: Screen, val review: PlanReview? = null, val notice: ReviewNotice? = null)

/** The review stays on screen, under its dialogs, until the import ends. */
private fun BackupUiState.shownReview(): ShownScreen? = when (this) {
    is BackupUiState.Reviewing -> ShownScreen(Screen.IMPORT_REVIEW, review, notice)
    is BackupUiState.Confirming -> ShownScreen(Screen.IMPORT_REVIEW, review)
    is BackupUiState.Importing -> ShownScreen(Screen.IMPORT_REVIEW, review)
    BackupUiState.Idle,
    BackupUiState.ExportPassword,
    BackupUiState.ExportChoosingFile,
    BackupUiState.Exporting,
    BackupUiState.ImportChoosingFile,
    is BackupUiState.ImportPassword,
    BackupUiState.ImportReading,
    -> null
}

/**
 * Root of the UI: switches between the accounts list, the add screen, Settings, About and the
 * import review, and hosts the backup dialogs and the system file pickers. The backup flow lives
 * in [backupViewModel] and is never saved: after process death it starts again from the list.
 * [themeMode] is the current theme choice and [security] the Security section, shown and changed on
 * the Settings screen.
 *
 * While [lockState] is locked only the lock screen is composed ([AppLockGate]): no screen, no
 * dialog and none of the view models' UI state. The file pickers, the chosen page and the reload
 * after an import stay outside the gate, so a picker result that arrives while the app is
 * locked (for example with "Lock after: Immediately") still reaches the backup flow, which then
 * waits behind the lock screen. [onLeaveLocked] is Back on the lock screen. [onCopyCode] copies a
 * code (and schedules its removal from the clipboard).
 */
@Composable
internal fun TumblerApp(
    viewModel: AccountListViewModel,
    backupViewModel: BackupViewModel,
    lockState: LockState,
    appLock: AppLock,
    onLeaveLocked: () -> Unit,
    onCopyCode: (String) -> Unit,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    security: SecuritySettings = SecuritySettings(),
    securityActions: SecuritySettingsActions = SecuritySettingsActions(),
) {
    // The screen chosen by the user (list, add, settings or about); the import review overrides it.
    // Kept outside the lock gate, so unlocking returns to it.
    var page by rememberSaveable { mutableStateOf(Screen.LIST) }
    val context = LocalContext.current
    val resolver = context.applicationContext.contentResolver

    // Registered on every composition, so a result that arrives after the activity was
    // recreated still reaches the view model. The pickers need no storage permission.
    val createBackupFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)) { uri ->
        backupViewModel.exportFileChosen(uri?.let { DocumentBackupFile(resolver, it) })
    }
    val openBackupFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        backupViewModel.importFileChosen(uri?.let { DocumentBackupFile(resolver, it) })
    }

    LaunchedEffect(backupViewModel, viewModel) {
        backupViewModel.reloadRequests.collect { viewModel.reload() }
    }

    AppLockGate(state = lockState, lock = appLock, onLeave = onLeaveLocked) {
        UnlockedApp(
            page = page,
            onPageChange = { page = it },
            viewModel = viewModel,
            backupViewModel = backupViewModel,
            themeMode = themeMode,
            onCopyCode = onCopyCode,
            onThemeModeChange = onThemeModeChange,
            security = security,
            securityActions = securityActions,
            onImportBackup = {
                // A second tap while the picker opens gets false: one picker only.
                if (backupViewModel.startImport()) {
                    try {
                        openBackupFile.launch(arrayOf("*/*"))
                    } catch (e: ActivityNotFoundException) {
                        backupViewModel.importPickerUnavailable()
                    }
                }
            },
            onChooseExportFile = {
                try {
                    createBackupFile.launch(suggestedBackupFileName(LocalDate.now()))
                } catch (e: ActivityNotFoundException) {
                    backupViewModel.exportPickerUnavailable()
                }
            },
        )
    }
}

/** Everything the app shows while it is unlocked: the screens and the backup dialogs. */
@Composable
private fun UnlockedApp(
    page: Screen,
    onPageChange: (Screen) -> Unit,
    viewModel: AccountListViewModel,
    backupViewModel: BackupViewModel,
    onCopyCode: (String) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    security: SecuritySettings,
    securityActions: SecuritySettingsActions,
    onImportBackup: () -> Unit,
    onChooseExportFile: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val addState by viewModel.addState.collectAsStateWithLifecycle()
    val backupState by backupViewModel.state.collectAsStateWithLifecycle()
    val backupMessage by backupViewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current

    fun closeAdd() {
        onPageChange(Screen.LIST)
        viewModel.resetAddState()
    }

    LaunchedEffect(addState.saved) {
        if (addState.saved) closeAdd()
    }

    val shown = backupState.shownReview() ?: ShownScreen(page)

    BackHandler(enabled = shown.screen == Screen.ADD, onBack = ::closeAdd)
    BackHandler(enabled = shown.screen == Screen.SETTINGS || shown.screen == Screen.ABOUT) { onPageChange(Screen.LIST) }
    // Back on the review cancels the import; while it is being written, Back does nothing.
    BackHandler(enabled = shown.screen == Screen.IMPORT_REVIEW, onBack = backupViewModel::cancelImport)

    // The screens are opaque, so the background shows through while they cross-fade.
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        AnimatedContent(
            targetState = shown,
            contentKey = { it.screen },
            transitionSpec = {
                screenTransition(forward = targetState.screen > initialState.screen, layoutDirection = layoutDirection)
            },
            label = "screen",
        ) { target ->
            // The screen that is leaving is only drawn: no semantics, so TalkBack and tests
            // never find two screens at once.
            val leaving = target.screen != shown.screen
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (leaving) Modifier.clearAndSetSemantics { } else Modifier),
            ) {
                when (target.screen) {
                    Screen.ADD -> AddAccountScreen(
                        error = addState.error,
                        saving = addState.saving,
                        onSave = viewModel::add,
                        onCancel = ::closeAdd,
                        onInputChange = viewModel::resetAddState,
                    )
                    Screen.LIST -> AccountListScreen(
                        state = state,
                        onAddClick = { onPageChange(Screen.ADD) },
                        onCopyCode = onCopyCode,
                        onNextHotpCode = viewModel::nextHotpCode,
                        onDelete = viewModel::delete,
                        onActionFailureShown = viewModel::actionFailureShown,
                        onExportBackup = backupViewModel::startExport,
                        onStartNewStorageKey = viewModel::startNewStorageKey,
                        onRetryStorage = viewModel::retryStorage,
                        onOpenSettings = { onPageChange(Screen.SETTINGS) },
                        onOpenAbout = { onPageChange(Screen.ABOUT) },
                        onImportBackup = onImportBackup,
                    )
                    Screen.SETTINGS -> SettingsScreen(
                        themeMode = themeMode,
                        onThemeModeChange = onThemeModeChange,
                        onBack = { onPageChange(Screen.LIST) },
                        security = security,
                        securityActions = securityActions,
                    )
                    Screen.ABOUT -> AboutScreen(
                        version = remember(context) { context.appVersion() },
                        onOpenSource = { context.openLink(SOURCE_CODE_URL) },
                        onBack = { onPageChange(Screen.LIST) },
                    )
                    Screen.IMPORT_REVIEW -> ImportReviewScreen(
                        review = checkNotNull(target.review),
                        notice = target.notice,
                        onDecision = backupViewModel::setDecision,
                        onContinue = backupViewModel::continueImport,
                        onCancel = backupViewModel::cancelImport,
                    )
                }
            }
        }
    }

    BackupDialogHost(
        state = backupState,
        message = backupMessage,
        viewModel = backupViewModel,
        onChooseExportFile = onChooseExportFile,
    )
}
