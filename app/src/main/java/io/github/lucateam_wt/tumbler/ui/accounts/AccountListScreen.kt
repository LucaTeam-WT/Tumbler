package io.github.lucateam_wt.tumbler.ui.accounts

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.lucateam_wt.tumbler.R
import io.github.lucateam_wt.tumbler.ui.navigation.AppDrawerSheet
import io.github.lucateam_wt.tumbler.ui.navigation.DrawerAccess
import io.github.lucateam_wt.tumbler.ui.navigation.DrawerTags
import io.github.lucateam_wt.tumbler.ui.navigation.drawerAccess
import io.github.lucateam_wt.tumbler.ui.theme.Spacing
import kotlinx.coroutines.launch

/** Motion of cards when accounts are added, deleted or reordered. */
private const val ITEM_FADE_IN_MILLIS = 250
private const val ITEM_FADE_OUT_MILLIS = 200
private const val ITEM_PLACEMENT_MILLIS = 300

/** Crossfade between the loading, empty, error and list states. */
private const val CONTENT_FADE_MILLIS = 300

/** One tick of the view model; the shared countdown sweep lasts exactly this long. */
private const val SWEEP_MILLIS = 1000

/**
 * Narrowest a card gets in the grid: phones in portrait (up to about 660 dp wide) show one column,
 * landscape phones, foldables and tablets two or more.
 */
private val CARD_MIN_WIDTH = 320.dp

/** Size of the round icon of the empty and no-match states. */
private val STATE_ICON_SIZE = 72.dp
private val STATE_ICON_PADDING = 20.dp

/** Room under the last card so the add button never covers it. */
private val FAB_CLEARANCE = 88.dp

/** Test tags for the parts of the list that tests need to reach. */
internal object AccountListTags {
    fun row(id: String) = "account-row-$id"
    fun menuButton(id: String) = "account-menu-button-$id"
    fun hotpButton(id: String) = "account-hotp-button-$id"
    const val MENU_COPY = "account-menu-copy"
    const val MENU_NEXT_CODE = "account-menu-next-code"
    const val MENU_DELETE = "account-menu-delete"
    const val NEXT_CODE = "account-next-code"
    const val HOTP_ERROR = "account-hotp-error"
    const val ADD_BUTTON = "account-add-button"
    const val AVATAR = "account-avatar"
    const val RING = "account-ring"
    const val GRID = "account-grid"
    const val SEARCH_BUTTON = "account-search-button"
    const val SEARCH_FIELD = "account-search-field"
    const val SEARCH_CLOSE = "account-search-close"
    const val SEARCH_CLEAR = "account-search-clear"
    const val NO_MATCHES = "account-no-matches"
    const val EMPTY = "account-empty"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountListScreen(
    state: AccountListUiState,
    onAddClick: () -> Unit,
    onCopyCode: (String) -> Unit,
    onNextHotpCode: (String) -> Unit,
    onDelete: (String) -> Unit,
    onActionFailureShown: () -> Unit,
    modifier: Modifier = Modifier,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onStartNewStorageKey: () -> Unit = {},
    onRetryStorage: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.account_code_copied)
    val actionFailedMessage = stringResource(R.string.accounts_action_failed)
    val noAccountsMessage = stringResource(R.string.backup_export_no_accounts)
    val importNeedsNewKeyMessage = stringResource(R.string.backup_import_needs_new_key)
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmNewKey by rememberSaveable { mutableStateOf(false) }
    // While accounts are being moved to the storage key, nothing may add, import or export.
    val migrating = state.migration != null
    val access = drawerAccess(state)
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val sweep = rememberSharedSweep(state.clockSecond, active = state.accounts.any { it is AccountItem.TotpItem })
    val topBarScroll = TopAppBarDefaults.pinnedScrollBehavior()

    // Search: kept in memory only (`remember`, not `rememberSaveable`), never logged or stored.
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val searchable = !migrating && !state.isLoading && state.accounts.isNotEmpty()
    fun closeSearch() {
        searchOpen = false
        query = ""
    }
    // Nothing left to search (the last account was deleted, or a migration started): close it.
    LaunchedEffect(searchable) {
        if (!searchable) closeSearch()
    }
    BackHandler(enabled = searchOpen) { closeSearch() }

    // The migration can start while the drawer is open (or it comes back open after process death).
    LaunchedEffect(access) {
        if (access == DrawerAccess.HIDDEN && !drawerState.isClosed) drawerState.snapTo(DrawerValue.Closed)
    }

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun closeDrawerThen(action: () -> Unit) {
        scope.launch { drawerState.close() }
        action()
    }

    val exportBackup: () -> Unit = {
        // A short message instead of a password dialog for an empty backup.
        if (state.nothingToExport) showMessage(noAccountsMessage) else onExportBackup()
    }
    val importBackup: () -> Unit = {
        // An import would be refused: say why before a file is picked.
        if (access == DrawerAccess.IMPORT_REFUSED) showMessage(importNeedsNewKeyMessage) else onImportBackup()
    }

    LaunchedEffect(state.actionFailed) {
        if (state.actionFailed) {
            onActionFailureShown()
            // Launched in the screen's scope: clearing the flag restarts this effect, which
            // would cancel (and dismiss) a snackbar shown from inside it.
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(actionFailedMessage)
            }
        }
    }

    val performAction: (AccountItem, CardAction) -> Unit = { item, action ->
        when (action) {
            CardAction.COPY_CODE -> item.copyableCode()?.let { code ->
                onCopyCode(code)
                showMessage(copiedMessage)
            }
            CardAction.NEXT_CODE -> onNextHotpCode(item.id)
            CardAction.DELETE -> pendingDeleteId = item.id
        }
    }

    // The drawer replaces the top bar's three-dots menu; [drawerAccess] decides whether it is offered.
    ModalNavigationDrawer(
        drawerContent = {
            AppDrawerSheet(
                drawerState = drawerState,
                onAccounts = { scope.launch { drawerState.close() } },
                onExport = { closeDrawerThen(exportBackup) },
                onImport = { closeDrawerThen(importBackup) },
                onSettings = { closeDrawerThen(onOpenSettings) },
                onAbout = { closeDrawerThen(onOpenAbout) },
            )
        },
        modifier = modifier,
        drawerState = drawerState,
        // No swipe while the drawer is hidden; while it is open, Back, the scrim and a swipe close it.
        gesturesEnabled = access != DrawerAccess.HIDDEN,
    ) {
        Scaffold(
            modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection),
            topBar = {
                TopAppBar(
                    title = {
                        if (searchOpen) {
                            SearchField(query = query, onQueryChange = { query = it })
                        } else {
                            Text(stringResource(R.string.accounts_title))
                        }
                    },
                    scrollBehavior = topBarScroll,
                    actions = {
                        if (searchOpen && query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }, modifier = Modifier.testTag(AccountListTags.SEARCH_CLEAR)) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = stringResource(R.string.accounts_search_clear),
                                )
                            }
                        } else if (!searchOpen && searchable) {
                            IconButton(onClick = { searchOpen = true }, modifier = Modifier.testTag(AccountListTags.SEARCH_BUTTON)) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_search),
                                    contentDescription = stringResource(R.string.accounts_search),
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        if (searchOpen) {
                            IconButton(onClick = { closeSearch() }, modifier = Modifier.testTag(AccountListTags.SEARCH_CLOSE)) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_arrow_back),
                                    contentDescription = stringResource(R.string.accounts_search_close),
                                )
                            }
                        } else if (access != DrawerAccess.HIDDEN) {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag(DrawerTags.OPEN_BUTTON),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_menu),
                                    contentDescription = stringResource(R.string.drawer_open),
                                )
                            }
                        }
                    },
                )
            },
            floatingActionButton = {
                if (!migrating) {
                    FloatingActionButton(
                        onClick = onAddClick,
                        modifier = Modifier.testTag(AccountListTags.ADD_BUTTON),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        // Depth by color, not by a shadow.
                        elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                    ) {
                        // Icon-only button: it gets its accessible name only from the icon, so the icon
                        // carries the description (null would make TalkBack announce an unnamed button).
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.accounts_add),
                        )
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { scaffoldPadding ->
            val notice = state.storageNotice?.takeIf { !migrating && !state.isLoading }
            val layoutDirection = LocalLayoutDirection.current
            // With a banner, the content below it starts under the banner instead of under the app bar.
            val innerPadding = if (notice == null) {
                scaffoldPadding
            } else {
                PaddingValues(
                    start = scaffoldPadding.calculateStartPadding(layoutDirection),
                    top = 0.dp,
                    end = scaffoldPadding.calculateEndPadding(layoutDirection),
                    bottom = scaffoldPadding.calculateBottomPadding(),
                )
            }
            Column(Modifier.fillMaxSize().padding(top = if (notice == null) 0.dp else scaffoldPadding.calculateTopPadding())) {
                if (notice != null) {
                    StorageBanner(
                        notice = notice,
                        onStartNewKey = { confirmNewKey = true },
                        onRetry = onRetryStorage,
                        modifier = Modifier.padding(
                            start = scaffoldPadding.calculateStartPadding(layoutDirection) + Spacing.screen,
                            top = Spacing.s,
                            end = scaffoldPadding.calculateEndPadding(layoutDirection) + Spacing.screen,
                            bottom = Spacing.s,
                        ),
                    )
                }
                val contentKind = when {
                    migrating -> ContentKind.Migrating
                    state.isLoading -> ContentKind.Loading
                    state.accounts.isEmpty() && state.loadFailed -> ContentKind.Failed
                    state.accounts.isEmpty() -> ContentKind.Empty
                    else -> ContentKind.List
                }
                // The list that fades out after the last account was deleted keeps drawing its old cards.
                val lastAccounts = remember { arrayOfNulls<List<AccountItem>>(1) }
                if (state.accounts.isNotEmpty()) lastAccounts[0] = state.accounts
                Crossfade(
                    targetState = contentKind,
                    modifier = Modifier.weight(1f),
                    animationSpec = tween(CONTENT_FADE_MILLIS, easing = FastOutSlowInEasing),
                    label = "accounts-content",
                ) { shown ->
                    // Content that is fading out is only drawn: it has no semantics, so TalkBack and
                    // tests never see two states at once.
                    val exiting = shown != contentKind
                    val frame = Modifier
                        .fillMaxSize()
                        .then(if (exiting) Modifier.clearAndSetSemantics { } else Modifier)
                    when (shown) {
                        ContentKind.Migrating -> {
                            // A progress that fades out keeps its last value; the list is never drawn under it.
                            state.migration?.let { MigrationState(it, frame.padding(innerPadding)) }
                                ?: LoadingState(frame.padding(innerPadding))
                        }
                        ContentKind.Loading -> LoadingState(frame.padding(innerPadding))
                        ContentKind.Failed ->
                            MessageState(
                                title = stringResource(R.string.accounts_load_failed_title),
                                body = stringResource(R.string.accounts_load_failed_body),
                                modifier = frame.padding(innerPadding),
                            )
                        // The add button is the one call to action; the text points at it.
                        ContentKind.Empty ->
                            MessageState(
                                title = stringResource(R.string.accounts_empty_title),
                                body = stringResource(R.string.accounts_empty_body),
                                icon = R.drawable.ic_lock,
                                modifier = frame.padding(innerPadding).testTag(AccountListTags.EMPTY),
                            )
                        ContentKind.List -> {
                            val all = if (exiting) lastAccounts[0].orEmpty() else state.accounts
                            val accounts = remember(all, query) { filterAccounts(all, query) }
                            if (accounts.isEmpty()) {
                                MessageState(
                                    title = stringResource(R.string.accounts_no_matches_title),
                                    body = stringResource(R.string.accounts_no_matches_body),
                                    icon = R.drawable.ic_search,
                                    announce = true,
                                    modifier = frame.padding(innerPadding).testTag(AccountListTags.NO_MATCHES),
                                )
                            } else LazyVerticalGrid(
                                columns = GridCells.Adaptive(CARD_MIN_WIDTH),
                                modifier = frame.testTag(AccountListTags.GRID),
                                contentPadding = PaddingValues(
                                    start = innerPadding.calculateStartPadding(layoutDirection) + Spacing.screen,
                                    top = innerPadding.calculateTopPadding() + Spacing.s,
                                    end = innerPadding.calculateEndPadding(layoutDirection) + Spacing.screen,
                                    bottom = innerPadding.calculateBottomPadding() + FAB_CLEARANCE,
                                ),
                                verticalArrangement = Arrangement.spacedBy(Spacing.s),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                            ) {
                                if (state.loadFailed) {
                                    item(key = "load-failed", span = { GridItemSpan(maxLineSpan) }) {
                                        Text(
                                            text = stringResource(R.string.accounts_load_failed_body),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.animateItem(
                                                fadeInSpec = itemFadeIn(),
                                                placementSpec = itemPlacement(),
                                                fadeOutSpec = itemFadeOut(),
                                            ),
                                        )
                                    }
                                }
                                items(accounts, key = { it.id }) { item ->
                                    AccountCard(
                                        item = item,
                                        sweep = sweep,
                                        onAction = { performAction(item, it) },
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = itemFadeIn(),
                                            placementSpec = itemPlacement(),
                                            fadeOutSpec = itemFadeOut(),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // The dialog survives process death; it shows only while a new key is still required (not
    // while storage is prepared again), so a confirm is never silently ignored.
    LaunchedEffect(confirmNewKey, state.writesBlocked, state.isLoading, migrating) {
        if (confirmNewKey && !state.writesBlocked && !state.isLoading && !migrating) confirmNewKey = false
    }
    if (confirmNewKey && state.writesBlocked && !migrating) {
        NewStorageKeyDialog(
            onConfirm = {
                confirmNewKey = false
                onStartNewStorageKey()
            },
            onDismiss = { confirmNewKey = false },
        )
    }

    val deleteTarget = state.accounts.firstOrNull { it.id == pendingDeleteId }
    if (deleteTarget != null) {
        DeleteDialog(
            item = deleteTarget,
            onConfirm = {
                pendingDeleteId = null
                onDelete(deleteTarget.id)
            },
            onDismiss = { pendingDeleteId = null },
        )
    }
}

/**
 * The search text field shown in the top bar while search is open. It takes the focus when it
 * appears. A plain text field with a hint and no box: it is as tall as its line, so it fits the
 * top bar at large font sizes. The keyboard is asked not to correct the text; the query only
 * filters the list in memory and is never saved.
 */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(AccountListTags.SEARCH_FIELD),
        singleLine = true,
        textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Search,
        ),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.accounts_search_hint),
                        style = style,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                field()
            }
        },
    )
}

/**
 * The screen's one countdown sweep: a value that goes from 0 to 1 over each second, restarted
 * whenever [clockSecond] (the view model's tick) changes. Every card's ring reads it while it
 * draws, so there is no timer or animation per card, and a frame of the sweep redraws the rings
 * without recomposing anything. With animations off in the system settings it stays at 0, so each
 * ring shows the value of the current tick. It only runs while [active] (some card is a TOTP
 * card), so a list without a countdown draws no frames for it.
 */
@Composable
private fun rememberSharedSweep(clockSecond: Long, active: Boolean): () -> Float {
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(clockSecond, active) {
        sweep.snapTo(0f)
        if (active && coroutineContext[MotionDurationScale]?.scaleFactor != 0f) {
            sweep.animateTo(1f, tween(SWEEP_MILLIS, easing = LinearEasing))
        }
    }
    return remember(sweep) { { sweep.value } }
}

/** Which of the mutually exclusive contents the accounts screen shows. */
private enum class ContentKind { Migrating, Loading, Failed, Empty, List }

private fun itemFadeIn() = tween<Float>(ITEM_FADE_IN_MILLIS, easing = FastOutSlowInEasing)

private fun itemFadeOut() = tween<Float>(ITEM_FADE_OUT_MILLIS, easing = FastOutSlowInEasing)

private fun itemPlacement() = tween<IntOffset>(ITEM_PLACEMENT_MILLIS, easing = FastOutSlowInEasing)

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.accounts_loading)
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.semantics { contentDescription = description })
    }
}

@Composable
private fun MessageState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    announce: Boolean = false,
) {
    Column(
        modifier = modifier.padding(Spacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            // Decorative: the title says what the state is.
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(STATE_ICON_PADDING).size(STATE_ICON_SIZE - STATE_ICON_PADDING * 2),
                )
            }
            Spacer(Modifier.height(Spacing.l))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                heading()
                // Said once when it appears (for example while typing a search), never repeated.
                if (announce) liveRegion = LiveRegionMode.Polite
            },
        )
        Spacer(Modifier.height(Spacing.s))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DeleteDialog(item: AccountItem, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
        title = { Text(stringResource(R.string.delete_dialog_title)) },
        text = { Text(stringResource(R.string.delete_dialog_body, item.displayName())) },
        confirmButton = {
            // A destructive action: the error color sets it apart from Cancel.
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.delete_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.add_cancel)) }
        },
    )
}
