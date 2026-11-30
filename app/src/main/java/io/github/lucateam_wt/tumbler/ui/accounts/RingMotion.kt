package io.github.lucateam_wt.tumbler.ui.accounts

/**
 * Pure helpers for the countdown ring. The view model ticks once per second; between two ticks
 * one shared value for the whole screen goes from 0 to 1 ([ringProgress]'s `fraction`), so every
 * ring moves smoothly without a timer or animation of its own.
 */

/** Seconds left from which the countdown shows [CountdownPhase.ENDING]. */
internal const val ENDING_SECONDS = 5

/** How the countdown looks: calm, or ending (attention color and a heavier stroke). */
internal enum class CountdownPhase { CALM, ENDING }

/** The phase for [secondsRemaining] (`1..period` for a live TOTP card): the last [ENDING_SECONDS] seconds end. */
internal fun countdownPhase(secondsRemaining: Int): CountdownPhase =
    if (secondsRemaining <= ENDING_SECONDS) CountdownPhase.ENDING else CountdownPhase.CALM

/** Ring fill at the moment a tick reports [secondsRemaining] (`1..period` for a live TOTP row). */
internal fun ringProgressAtStart(secondsRemaining: Int, period: Int): Float =
    (secondsRemaining.toFloat() / period).coerceIn(0f, 1f)

/** Ring fill one second later, the value the sweep of the current second ends at. */
internal fun ringProgressAtEnd(secondsRemaining: Int, period: Int): Float =
    ringProgressAtStart((secondsRemaining - 1).coerceAtLeast(0), period)

/**
 * Ring fill [fraction] (`0..1`, clamped) of the way through the second that a tick reported
 * [secondsRemaining] for: [ringProgressAtStart] at 0, [ringProgressAtEnd] at 1, linear between.
 * A new tick restarts the fraction at 0, so a period restart jumps to a full ring instead of
 * sweeping backwards.
 */
internal fun ringProgress(secondsRemaining: Int, period: Int, fraction: Float): Float {
    val start = ringProgressAtStart(secondsRemaining, period)
    val end = ringProgressAtEnd(secondsRemaining, period)
    return start + (end - start) * fraction.coerceIn(0f, 1f)
}

/**
 * Whether the ring must jump (snap) to the start value of the new second instead of animating
 * there from where it is. Only a normal tick, exactly one second after the previous one, keeps
 * the sweep going. The first tick, a period restart (the remaining seconds jump back up, so the
 * ring would otherwise sweep backwards) and a gap of several seconds (for example after the app
 * was paused) all snap.
 */
internal fun ringShouldSnap(previousSeconds: Int?, currentSeconds: Int): Boolean =
    previousSeconds == null || currentSeconds != previousSeconds - 1
