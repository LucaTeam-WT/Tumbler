package io.github.lucateam_wt.tumbler.ui.accounts

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.lucateam_wt.tumbler.R
import io.github.lucateam_wt.tumbler.ui.theme.CodeTextStyles
import io.github.lucateam_wt.tumbler.ui.theme.LocalAvatarColors
import io.github.lucateam_wt.tumbler.ui.theme.Spacing

/** From this font scale on, issuer and account name may use two lines instead of one. */
private const val LARGE_FONT_SCALE = 1.3f

/** Fade and size change of the next TOTP code when it appears. */
private const val NEXT_CODE_MOTION_MILLIS = 400

/** Exit of the next TOTP code. */
internal const val NEXT_CODE_EXIT_MILLIS = 300

/** Color and stroke change of the countdown when it enters or leaves its last seconds. */
private const val RING_PHASE_MILLIS = 300

private val AVATAR_MIN_SIZE = 40.dp
private val RING_SIZE = 32.dp
private val RING_STROKE_CALM = 3.dp
private val RING_STROKE_ENDING = 5.dp

/** Puts the menu button's center on the avatar's center (16 dp padding + half of 40 dp, minus half of 48 dp). */
private val BUTTON_TOP_INSET = 12.dp

/** Puts the HOTP button's center on the code line's center (16 dp padding + half of 40 dp, minus half of 48 dp). */
private val BUTTON_BOTTOM_INSET = 12.dp

/**
 * Space the card content leaves at the end of its header and code rows for the buttons drawn over
 * it (the menu button, and the HOTP next-code button): the 48 dp touch target plus its 4 dp inset
 * from the card edge, minus the 16 dp content padding, plus a 4 dp gap.
 */
private val BUTTON_SLOT = Spacing.minTouchTarget + Spacing.xs - Spacing.m + Spacing.xs

/**
 * Something the user can do with an account card. Each action is offered in the card's menu and
 * as a TalkBack custom action; to add one (edit, show QR, pin), add a value here, list it in
 * [cardActions] and handle it in [AccountListScreen].
 *
 * @property label menu item text.
 * @property labelForAccount accessibility label that names the account (one `%1$s`).
 */
internal enum class CardAction(
    @StringRes val label: Int,
    @StringRes val labelForAccount: Int,
    @DrawableRes val icon: Int,
    val tag: String,
) {
    COPY_CODE(
        R.string.action_copy_code,
        R.string.action_copy_code_for,
        R.drawable.ic_content_copy,
        AccountListTags.MENU_COPY,
    ),
    NEXT_CODE(
        R.string.account_next_code,
        R.string.action_next_code_for,
        R.drawable.ic_refresh,
        AccountListTags.MENU_NEXT_CODE,
    ),
    DELETE(
        R.string.account_delete,
        R.string.action_delete_for,
        R.drawable.ic_delete,
        AccountListTags.MENU_DELETE,
    ),
}

/** The code the card can copy, or `null` if there is none (unavailable, or HOTP before the first code). */
internal fun AccountItem.copyableCode(): String? = when (this) {
    is AccountItem.TotpItem -> code
    is AccountItem.HotpItem -> code
    is AccountItem.UnavailableItem -> null
}

internal fun AccountItem.cardActions(): List<CardAction> = when (this) {
    is AccountItem.TotpItem -> listOf(CardAction.COPY_CODE, CardAction.DELETE)
    is AccountItem.HotpItem -> listOfNotNull(
        CardAction.COPY_CODE.takeIf { code != null },
        CardAction.NEXT_CODE,
        CardAction.DELETE,
    )
    is AccountItem.UnavailableItem -> listOf(CardAction.DELETE)
}

/** "Issuer (name)", or just the name when there is no issuer. Used in action labels and dialogs. */
internal fun AccountItem.displayName(): String =
    if (issuer.isEmpty()) accountName else "$issuer ($accountName)"

/**
 * One account card: avatar, issuer, account name, the current code, and for TOTP the next code
 * (in the last seconds of a step) and the countdown; for HOTP a button for the next code.
 *
 * The card's content is one clickable, merged accessibility node with a single description
 * ([cardDescription]: names, the code read digit by digit, seconds left), so TalkBack reads one
 * sentence instead of each text; the texts inside stay in the semantics tree for tests but are
 * hidden from accessibility services, and the ring has no semantics at all. Nothing is a live
 * region, so the changing seconds are never announced on their own. The menu button and the HOTP
 * button are separate nodes beside the content, so they never merge into it.
 *
 * Tap copies the code (a card without a code opens the menu instead). Long press does nothing:
 * it is reserved for a later multi-select. [sweep] is the screen's one shared progress through
 * the current second (`0..1`), read only while the ring draws.
 */
@Composable
internal fun AccountCard(
    item: AccountItem,
    sweep: () -> Float,
    onAction: (CardAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val name = item.displayName()
    val actions = item.cardActions()
    val hasCode = item.copyableCode() != null
    val customActions = actions.map { action ->
        CustomAccessibilityAction(stringResource(action.labelForAccount, name)) {
            onAction(action)
            true
        }
    }
    val tapLabel = stringResource(if (hasCode) R.string.action_copy_code else R.string.action_show_options)
    val description = cardDescription(item)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Box {
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag(AccountListTags.row(item.id))
                    // A plain click: long press is reserved for a later multi-select.
                    .clickable(onClickLabel = tapLabel) {
                        if (hasCode) onAction(CardAction.COPY_CODE) else menuOpen = true
                    }
                    .semantics {
                        contentDescription = description
                        this.customActions = customActions
                    }
                    .padding(Spacing.m),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(item)
                    Spacer(Modifier.width(Spacing.m))
                    Names(item, Modifier.weight(1f))
                    Spacer(Modifier.width(BUTTON_SLOT))
                }
                Messages(item)
                if (item !is AccountItem.UnavailableItem) {
                    Spacer(Modifier.height(Spacing.s))
                    CodeRow(item, sweep)
                }
            }
            Box(Modifier.align(Alignment.TopEnd).padding(top = BUTTON_TOP_INSET, end = Spacing.xs)) {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.testTag(AccountListTags.menuButton(item.id)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_vert),
                        contentDescription = stringResource(R.string.action_more_options_for, name),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    actions.forEach { action ->
                        DropdownMenuItem(
                            text = { Text(stringResource(action.label)) },
                            leadingIcon = { Icon(painterResource(action.icon), contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onAction(action)
                            },
                            modifier = Modifier.testTag(action.tag),
                        )
                    }
                }
            }
            if (item is AccountItem.HotpItem) {
                FilledTonalIconButton(
                    onClick = { onAction(CardAction.NEXT_CODE) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = Spacing.xs, bottom = BUTTON_BOTTOM_INSET)
                        .testTag(AccountListTags.hotpButton(item.id)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = stringResource(R.string.action_next_code_for, name),
                    )
                }
            }
        }
    }
}

/** Hides a visible text from accessibility services: the card's own description already says it. */
private val Decorative = Modifier.semantics { hideFromAccessibility() }

/**
 * What TalkBack reads for a card, in one sentence: issuer and account name, then the code digit by
 * digit, the next code when it is shown, and the seconds left; or why there is no code.
 */
@Composable
internal fun cardDescription(item: AccountItem): String {
    val parts = mutableListOf<String>()
    parts += if (item.issuer.isEmpty()) item.accountName else stringResource(R.string.account_card_name, item.issuer, item.accountName)
    when (item) {
        is AccountItem.TotpItem -> {
            parts += stringResource(R.string.account_card_code, spokenDigits(item.code))
            item.nextCode?.let { parts += stringResource(R.string.account_next_totp_code_description, spokenDigits(it)) }
            parts += pluralStringResource(R.plurals.account_seconds_remaining, item.secondsRemaining, item.secondsRemaining)
        }
        is AccountItem.HotpItem -> {
            parts += if (item.code != null) {
                stringResource(R.string.account_card_code, spokenDigits(item.code))
            } else {
                stringResource(R.string.account_hotp_no_code_description)
            }
            hotpErrorText(item.error)?.let { parts += stringResource(it) }
        }
        is AccountItem.UnavailableItem -> {
            parts += stringResource(unavailableTitle(item))
            parts += stringResource(unavailableBody(item))
        }
    }
    return parts.joinToString(", ")
}

@StringRes
private fun hotpErrorText(error: HotpError?): Int? = when (error) {
    HotpError.LIMIT_REACHED -> R.string.account_hotp_limit_reached
    HotpError.FAILED -> R.string.account_hotp_failed
    null -> null
}

@StringRes
private fun unavailableTitle(item: AccountItem.UnavailableItem) =
    if (item.temporary) R.string.account_temporarily_unavailable_title else R.string.account_unavailable_title

@StringRes
private fun unavailableBody(item: AccountItem.UnavailableItem) =
    if (item.temporary) R.string.account_temporarily_unavailable_body else R.string.account_unavailable_body

/**
 * A round letter avatar: the first letter of the issuer (or account name) on a color from the
 * fixed palette ([avatarToneIndex]). It grows with the font size so the letter never clips.
 */
@Composable
private fun Avatar(item: AccountItem) {
    val key = avatarKey(item.issuer, item.accountName)
    val tones = LocalAvatarColors.current
    val tone = tones[avatarToneIndex(key, tones.size)]
    val style = MaterialTheme.typography.titleMedium
    val size: Dp = with(LocalDensity.current) { maxOf(AVATAR_MIN_SIZE, style.lineHeight.toDp() + Spacing.s) }
    Box(
        modifier = Modifier
            .size(size)
            .background(tone.container, CircleShape)
            .testTag(AccountListTags.AVATAR),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            // A key without a letter or digit (for example only symbols) shows a neutral mark.
            text = avatarLetter(key) ?: "#",
            style = style,
            color = tone.content,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Decorative,
        )
    }
}

@Composable
private fun Names(item: AccountItem, modifier: Modifier = Modifier) {
    // Long names are cut with an ellipsis so one card cannot grow much taller than the others.
    // The card's description, the dialog and the custom actions still carry the full text.
    val nameMaxLines = if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) 2 else 1
    Column(modifier) {
        if (item.issuer.isNotEmpty()) {
            Text(
                text = item.issuer,
                style = MaterialTheme.typography.titleMedium,
                maxLines = nameMaxLines,
                overflow = TextOverflow.Ellipsis,
                modifier = Decorative,
            )
        }
        Text(
            text = item.accountName,
            style = if (item.issuer.isEmpty()) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (item.issuer.isEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = nameMaxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Decorative,
        )
    }
}

/** Why an unavailable card has no code, or why a HOTP card made none. Full width, under the names. */
@Composable
private fun Messages(item: AccountItem) {
    when (item) {
        is AccountItem.UnavailableItem -> {
            Spacer(Modifier.height(Spacing.s))
            Text(
                text = stringResource(unavailableTitle(item)),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error,
                modifier = Decorative,
            )
            Text(
                text = stringResource(unavailableBody(item)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Decorative,
            )
        }
        is AccountItem.HotpItem -> hotpErrorText(item.error)?.let { message ->
            Spacer(Modifier.height(Spacing.s))
            // A plain message in the neutral color: the account is fine, it just cannot make more codes.
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Decorative.testTag(AccountListTags.HOTP_ERROR),
            )
        }
        is AccountItem.TotpItem -> Unit
    }
}

/**
 * The code line. TOTP: the current code and, while it is set, the next code, then the countdown
 * at the end. HOTP: the code (or a placeholder before the first one) and room for the next-code
 * button drawn over the end. The codes wrap onto a second line instead of being cut when the
 * font is large.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CodeRow(item: AccountItem, sweep: () -> Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            when (item) {
                is AccountItem.TotpItem -> {
                    Code(item.code)
                    NextCode(item.nextCode)
                }
                is AccountItem.HotpItem -> if (item.code != null) {
                    Code(item.code)
                } else {
                    Text(
                        text = stringResource(R.string.account_hotp_no_code_placeholder),
                        style = CodeTextStyles.current,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Decorative,
                    )
                }
                is AccountItem.UnavailableItem -> Unit
            }
        }
        Spacer(Modifier.width(Spacing.m))
        when (item) {
            is AccountItem.TotpItem -> CountdownRing(item.secondsRemaining, item.period, sweep)
            // The HOTP button is drawn over this slot by the card.
            is AccountItem.HotpItem -> Spacer(Modifier.width(BUTTON_SLOT))
            is AccountItem.UnavailableItem -> Unit
        }
    }
}

@Composable
private fun Code(code: String) {
    Text(
        text = formatCode(code),
        style = CodeTextStyles.current,
        color = MaterialTheme.colorScheme.primary,
        modifier = Decorative,
    )
}

/**
 * The code of the next step, shown in the last seconds of the current one with a small label. It
 * is display-only: tapping the card copies the current code. On exit it keeps drawing the last
 * code while it fades, but drops its test tag at once; the card description already no longer
 * mentions it.
 */
@Composable
private fun NextCode(nextCode: String?) {
    // The content lambda can still run once when visibility turns false; it then falls back to
    // the last code of this card instead of using `!!`. A new window always sets it first.
    val last = remember { arrayOfNulls<String>(1) }
    if (nextCode != null) last[0] = nextCode
    AnimatedVisibility(
        visible = nextCode != null,
        enter = fadeIn(tween(NEXT_CODE_MOTION_MILLIS, easing = FastOutSlowInEasing)) +
            expandHorizontally(tween(NEXT_CODE_MOTION_MILLIS, easing = FastOutSlowInEasing), expandFrom = Alignment.Start),
        exit = fadeOut(tween(NEXT_CODE_EXIT_MILLIS, easing = FastOutSlowInEasing)) +
            shrinkHorizontally(tween(NEXT_CODE_EXIT_MILLIS, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Start),
    ) {
        val shown = nextCode ?: last[0]
        if (shown != null) {
            Column(if (nextCode == null) Modifier.clearAndSetSemantics { } else Modifier) {
                Text(
                    text = stringResource(R.string.account_next_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Decorative,
                )
                Text(
                    text = formatCode(shown),
                    style = CodeTextStyles.next,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = if (nextCode == null) Decorative else Decorative.testTag(AccountListTags.NEXT_CODE),
                )
            }
        }
    }
}

/**
 * The countdown ring: decorative (no semantics; the card description says the seconds left). It
 * draws [ringProgress] with the screen's shared [sweep], read only in the draw phase, so its
 * smooth motion recomposes nothing. In the last [ENDING_SECONDS] seconds it turns to the error
 * color with a heavier stroke.
 */
@Composable
private fun CountdownRing(secondsRemaining: Int, period: Int, sweep: () -> Float) {
    val ending = countdownPhase(secondsRemaining) == CountdownPhase.ENDING
    val color by animateColorAsState(
        targetValue = if (ending) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        animationSpec = tween(RING_PHASE_MILLIS, easing = FastOutSlowInEasing),
        label = "ring-color",
    )
    val stroke by animateDpAsState(
        targetValue = if (ending) RING_STROKE_ENDING else RING_STROKE_CALM,
        animationSpec = tween(RING_PHASE_MILLIS, easing = FastOutSlowInEasing),
        label = "ring-stroke",
    )
    CircularProgressIndicator(
        progress = { ringProgress(secondsRemaining, period, sweep()) },
        modifier = Modifier
            .size(RING_SIZE)
            // The tag first: semantics after clearAndSetSemantics on the same node are dropped.
            .testTag(AccountListTags.RING)
            .clearAndSetSemantics { },
        color = color,
        strokeWidth = stroke,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        strokeCap = StrokeCap.Round,
    )
}
