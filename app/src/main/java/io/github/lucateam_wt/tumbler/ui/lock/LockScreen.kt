package io.github.lucateam_wt.tumbler.ui.lock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lucateam_wt.tumbler.R
import io.github.lucateam_wt.tumbler.ui.theme.Spacing
import io.github.lucateam_wt.tumbler.lock.AppLock
import io.github.lucateam_wt.tumbler.lock.LockState

/** Test tags of the lock screen. */
internal object LockTags {
    const val SCREEN = "lock-screen"
    const val UNLOCK = "lock-unlock"
    const val FAILED = "lock-failed"
    const val PAUSED = "lock-paused"
    const val OPEN_PAUSED = "lock-open-paused"
}

/**
 * Shows [content] only while [state] is [LockState.Unlocked]. While locked, [content] is not
 * composed at all (no account name, issuer or code exists in the UI or its semantics tree):
 * only [LockScreen] is. The first time the lock screen is composed after the app became locked,
 * it shows the system prompt by itself ([AppLock.takeAutoPrompt]); later prompts come from its
 * button. [onLeave] is System Back on the lock screen: it must leave the app without showing
 * it (the activity moves its task to the back).
 */
@Composable
internal fun AppLockGate(state: LockState, lock: AppLock, onLeave: () -> Unit, content: @Composable () -> Unit) {
    when (state) {
        is LockState.Locked -> {
            LaunchedEffect(lock) {
                if (lock.takeAutoPrompt()) lock.unlock()
            }
            LockScreen(
                state = state,
                onUnlock = lock::unlock,
                onOpenWhilePaused = lock::openWhilePaused,
                onLeave = onLeave,
            )
        }
        LockState.Unlocked -> content()
    }
}

/**
 * The lock screen: the app name, a short line and one button. Unlock shows the system prompt;
 * while the lock is paused (the device has no screen lock) it says so and its button opens the
 * app. Back leaves the app ([onLeave]). It scrolls when it does not fit (large font scale,
 * landscape).
 */
@Composable
internal fun LockScreen(
    state: LockState.Locked,
    onUnlock: () -> Unit,
    onOpenWhilePaused: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onLeave)
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.l, vertical = Spacing.xl)
                .testTag(LockTags.SCREEN),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Decorative: the title says the app is locked.
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(Spacing.m + Spacing.xs).size(40.dp),
                )
            }
            Spacer(Modifier.height(Spacing.m))
            Text(
                text = stringResource(R.string.lock_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(Spacing.s))
            val message = when {
                state.paused -> R.string.lock_paused_message
                state.failed -> R.string.lock_failed
                else -> R.string.lock_message
            }
            Text(
                text = stringResource(message),
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.failed && !state.paused) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .then(
                        when {
                            state.paused -> Modifier.testTag(LockTags.PAUSED)
                            // TalkBack reads a failure when it appears.
                            state.failed -> Modifier.testTag(LockTags.FAILED).semantics { liveRegion = LiveRegionMode.Polite }
                            else -> Modifier
                        },
                    ),
            )
            Spacer(Modifier.height(Spacing.l))
            if (state.paused) {
                Button(
                    onClick = onOpenWhilePaused,
                    modifier = Modifier.widthIn(min = 200.dp, max = 480.dp).fillMaxWidth().testTag(LockTags.OPEN_PAUSED),
                ) {
                    Text(stringResource(R.string.lock_open_paused), textAlign = TextAlign.Center)
                }
            } else {
                Button(
                    onClick = onUnlock,
                    modifier = Modifier.widthIn(min = 200.dp, max = 480.dp).fillMaxWidth().testTag(LockTags.UNLOCK),
                ) {
                    Text(stringResource(R.string.lock_unlock), textAlign = TextAlign.Center)
                }
            }
        }
    }
}
