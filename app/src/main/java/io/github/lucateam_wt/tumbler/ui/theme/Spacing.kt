package io.github.lucateam_wt.tumbler.ui.theme

import androidx.compose.ui.unit.dp

/**
 * Spacing on an 8 dp grid ([xs] is the half step for tight pairs such as a title and its
 * subtitle). Screens use [screen] as their side margin.
 */
object Spacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val xxl = 48.dp

    /** Side margin of screen content. */
    val screen = 16.dp

    /** Smallest touch target (Material and WCAG 2.5.8 guidance). */
    val minTouchTarget = 48.dp
}
