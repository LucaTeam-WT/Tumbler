package io.github.lucateam_wt.tumbler.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.lucateam_wt.tumbler.R
import io.github.lucateam_wt.tumbler.ui.theme.Spacing
import io.github.lucateam_wt.tumbler.settings.LockTimeout
import io.github.lucateam_wt.tumbler.settings.ThemeMode

/** Test tags of the Settings screen. */
internal object SettingsTags {
    const val BACK = "settings-back"
    const val THEME_GROUP = "settings-theme-group"
    fun themeOption(mode: ThemeMode) = "settings-theme-${mode.storedValue}"

    const val APP_LOCK = "settings-app-lock"
    const val APP_LOCK_SUMMARY = "settings-app-lock-summary"
    const val LOCK_AFTER_GROUP = "settings-lock-after-group"
    fun lockAfterOption(timeout: LockTimeout) = "settings-lock-after-${timeout.storedValue}"
    const val BLOCK_SCREENSHOTS = "settings-block-screenshots"
    const val CLEAR_COPIED_CODES = "settings-clear-copied-codes"
}

/**
 * What the Security section shows.
 *
 * @property authenticationAvailable the device has a screen lock the app lock can use. Without
 *   one, the app lock cannot be turned on, and a lock that is on is paused.
 */
internal data class SecuritySettings(
    val appLockEnabled: Boolean = false,
    val authenticationAvailable: Boolean = true,
    val lockTimeout: LockTimeout = LockTimeout.DEFAULT,
    val blockScreenshots: Boolean = true,
    val clearCopiedCodes: Boolean = true,
)

/**
 * What the Security section's controls do. [onAppLockChange] must not change the lock by
 * itself: the app shows the system prompt first (`AppLock.turnOn` / `AppLock.turnOff`; turning
 * off needs none only while the device has no screen lock), and the switch follows the saved
 * setting, so a cancelled prompt leaves it where it was.
 */
internal class SecuritySettingsActions(
    val onAppLockChange: (Boolean) -> Unit = {},
    val onLockTimeoutChange: (LockTimeout) -> Unit = {},
    val onBlockScreenshotsChange: (Boolean) -> Unit = {},
    val onClearCopiedCodesChange: (Boolean) -> Unit = {},
)

private val ROW_MIN_HEIGHT = 56.dp

@get:StringRes
private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.LIGHT -> R.string.settings_theme_light
        ThemeMode.DARK -> R.string.settings_theme_dark
    }

@get:StringRes
internal val LockTimeout.label: Int
    get() = when (this) {
        LockTimeout.IMMEDIATELY -> R.string.settings_lock_after_immediately
        LockTimeout.SECONDS_30 -> R.string.settings_lock_after_30s
        LockTimeout.MINUTE_1 -> R.string.settings_lock_after_1m
        LockTimeout.MINUTES_5 -> R.string.settings_lock_after_5m
    }

/**
 * The app's settings, one section per topic: Theme, and Security (app lock, "Lock after",
 * screenshot blocking, clearing copied codes). A new setting gets its own row or [SettingsSection]
 * in the column below, its value from `SettingsRepository`, and its strings in both languages.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    security: SecuritySettings = SecuritySettings(),
    securityActions: SecuritySettingsActions = SecuritySettingsActions(),
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag(SettingsTags.BACK)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.add_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = Spacing.s),
        ) {
            SettingsSection(title = stringResource(R.string.settings_theme)) {
                RadioOptions(
                    options = ThemeMode.entries,
                    selected = themeMode,
                    label = { it.label },
                    groupTag = SettingsTags.THEME_GROUP,
                    optionTag = SettingsTags::themeOption,
                    onSelect = onThemeModeChange,
                )
            }
            HorizontalDivider(Modifier.padding(vertical = Spacing.s))
            SettingsSection(title = stringResource(R.string.settings_security)) {
                SecurityOptions(security, securityActions)
            }
        }
    }
}

@Composable
private fun SecurityOptions(security: SecuritySettings, actions: SecuritySettingsActions) {
    val lockOn = security.appLockEnabled
    val available = security.authenticationAvailable
    val (appLockSummary, summaryIsWarning) = when {
        lockOn && !available -> R.string.settings_app_lock_paused to true
        !available -> R.string.settings_app_lock_unavailable to false
        else -> R.string.settings_app_lock_summary to false
    }
    SwitchRow(
        title = stringResource(R.string.settings_app_lock),
        summary = stringResource(appLockSummary),
        summaryColor = if (summaryIsWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        checked = lockOn,
        // Without a screen lock it cannot be turned on, but a lock that is on can always be turned off.
        enabled = lockOn || available,
        tag = SettingsTags.APP_LOCK,
        summaryTag = SettingsTags.APP_LOCK_SUMMARY,
        onCheckedChange = actions.onAppLockChange,
    )
    Text(
        text = stringResource(R.string.settings_lock_after),
        style = MaterialTheme.typography.bodyLarge,
        color = if (lockOn) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA),
        modifier = Modifier.padding(start = Spacing.m, end = Spacing.m, top = 12.dp, bottom = Spacing.xs),
    )
    RadioOptions(
        options = LockTimeout.entries,
        selected = security.lockTimeout,
        label = { it.label },
        groupTag = SettingsTags.LOCK_AFTER_GROUP,
        optionTag = SettingsTags::lockAfterOption,
        enabled = lockOn,
        onSelect = actions.onLockTimeoutChange,
    )
    SwitchRow(
        title = stringResource(R.string.settings_block_screenshots),
        summary = stringResource(R.string.settings_block_screenshots_summary),
        checked = security.blockScreenshots,
        tag = SettingsTags.BLOCK_SCREENSHOTS,
        onCheckedChange = actions.onBlockScreenshotsChange,
    )
    SwitchRow(
        title = stringResource(R.string.settings_clear_copied_codes),
        summary = stringResource(R.string.settings_clear_copied_codes_summary),
        checked = security.clearCopiedCodes,
        tag = SettingsTags.CLEAR_COPIED_CODES,
        onCheckedChange = actions.onClearCopiedCodesChange,
    )
}

/** Material's opacity for disabled content. */
private const val DISABLED_ALPHA = 0.38f

/** A titled group of settings; the title is a heading for TalkBack. */
@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(horizontal = Spacing.m, vertical = 12.dp)
            .semantics { heading() },
    )
    content()
}

/**
 * A setting that is on or off: the whole row is the touch target and TalkBack reads one "switch"
 * with the title and the summary. The [Switch] has no click of its own.
 */
@Composable
private fun SwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    summaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    summaryTag: String? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_MIN_HEIGHT)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .testTag(tag)
            .padding(horizontal = Spacing.m, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val disabled = MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA)
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) Color.Unspecified else disabled,
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) summaryColor else disabled,
                modifier = if (summaryTag != null) Modifier.testTag(summaryTag) else Modifier,
            )
        }
        Spacer(Modifier.width(Spacing.m))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** Choices as one radio group: each whole row is the touch target. */
@Composable
private fun <T> RadioOptions(
    options: List<T>,
    selected: T,
    label: (T) -> Int,
    groupTag: String,
    optionTag: (T) -> String,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .selectableGroup()
            .testTag(groupTag),
    ) {
        options.forEach { option ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = ROW_MIN_HEIGHT)
                    .selectable(
                        selected = option == selected,
                        enabled = enabled,
                        onClick = { onSelect(option) },
                        role = Role.RadioButton,
                    )
                    .testTag(optionTag(option))
                    .padding(horizontal = Spacing.m, vertical = Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The row handles the click and carries the selected state, so the button has no
                // click of its own and TalkBack reads one "radio button" per option.
                RadioButton(selected = option == selected, onClick = null, enabled = enabled)
                Spacer(Modifier.width(Spacing.m))
                Text(
                    text = stringResource(label(option)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
