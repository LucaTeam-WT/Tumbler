package io.github.lucateam_wt.tumbler.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG AA contrast of the app's own color tokens (used without dynamic color) in both themes:
 * 4.5:1 for text, 3:1 for indicators and outlines.
 */
class ColorContrastTest {

    private class Scheme(
        val name: String,
        val primary: Long, val onPrimary: Long,
        val primaryContainer: Long, val onPrimaryContainer: Long,
        val secondary: Long, val onSecondary: Long,
        val secondaryContainer: Long, val onSecondaryContainer: Long,
        val tertiary: Long, val onTertiary: Long,
        val tertiaryContainer: Long, val onTertiaryContainer: Long,
        val error: Long, val onError: Long,
        val errorContainer: Long, val onErrorContainer: Long,
        val background: Long, val onBackground: Long,
        val onSurface: Long, val onSurfaceVariant: Long,
        val inverseSurface: Long, val inverseOnSurface: Long, val inversePrimary: Long,
        val outline: Long,
        val surfaces: Map<String, Long>,
    )

    private val light = with(LightTokens) {
        Scheme(
            "light",
            PRIMARY, ON_PRIMARY, PRIMARY_CONTAINER, ON_PRIMARY_CONTAINER,
            SECONDARY, ON_SECONDARY, SECONDARY_CONTAINER, ON_SECONDARY_CONTAINER,
            TERTIARY, ON_TERTIARY, TERTIARY_CONTAINER, ON_TERTIARY_CONTAINER,
            ERROR, ON_ERROR, ERROR_CONTAINER, ON_ERROR_CONTAINER,
            BACKGROUND, ON_BACKGROUND, ON_SURFACE, ON_SURFACE_VARIANT,
            INVERSE_SURFACE, INVERSE_ON_SURFACE, INVERSE_PRIMARY, OUTLINE,
            mapOf(
                "surface" to SURFACE,
                "surfaceBright" to SURFACE_BRIGHT,
                "surfaceDim" to SURFACE_DIM,
                "surfaceVariant" to SURFACE_VARIANT,
                "surfaceContainerLowest" to SURFACE_CONTAINER_LOWEST,
                "surfaceContainerLow" to SURFACE_CONTAINER_LOW,
                "surfaceContainer" to SURFACE_CONTAINER,
                "surfaceContainerHigh" to SURFACE_CONTAINER_HIGH,
                "surfaceContainerHighest" to SURFACE_CONTAINER_HIGHEST,
            ),
        )
    }

    private val dark = with(DarkTokens) {
        Scheme(
            "dark",
            PRIMARY, ON_PRIMARY, PRIMARY_CONTAINER, ON_PRIMARY_CONTAINER,
            SECONDARY, ON_SECONDARY, SECONDARY_CONTAINER, ON_SECONDARY_CONTAINER,
            TERTIARY, ON_TERTIARY, TERTIARY_CONTAINER, ON_TERTIARY_CONTAINER,
            ERROR, ON_ERROR, ERROR_CONTAINER, ON_ERROR_CONTAINER,
            BACKGROUND, ON_BACKGROUND, ON_SURFACE, ON_SURFACE_VARIANT,
            INVERSE_SURFACE, INVERSE_ON_SURFACE, INVERSE_PRIMARY, OUTLINE,
            mapOf(
                "surface" to SURFACE,
                "surfaceBright" to SURFACE_BRIGHT,
                "surfaceDim" to SURFACE_DIM,
                "surfaceVariant" to SURFACE_VARIANT,
                "surfaceContainerLowest" to SURFACE_CONTAINER_LOWEST,
                "surfaceContainerLow" to SURFACE_CONTAINER_LOW,
                "surfaceContainer" to SURFACE_CONTAINER,
                "surfaceContainerHigh" to SURFACE_CONTAINER_HIGH,
                "surfaceContainerHighest" to SURFACE_CONTAINER_HIGHEST,
            ),
        )
    }

    private fun assertContrast(label: String, a: Long, b: Long, minimum: Double, failures: MutableList<String>) {
        val ratio = contrastRatio(a, b)
        if (ratio < minimum) failures += "$label: %.2f < $minimum".format(ratio)
    }

    private fun failuresOf(s: Scheme): List<String> {
        val failures = mutableListOf<String>()
        val text = 4.5
        assertContrast("${s.name} onPrimary/primary", s.onPrimary, s.primary, text, failures)
        assertContrast("${s.name} onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer, text, failures)
        assertContrast("${s.name} onSecondary", s.onSecondary, s.secondary, text, failures)
        assertContrast("${s.name} onSecondaryContainer", s.onSecondaryContainer, s.secondaryContainer, text, failures)
        assertContrast("${s.name} onTertiary", s.onTertiary, s.tertiary, text, failures)
        assertContrast("${s.name} onTertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer, text, failures)
        assertContrast("${s.name} onError", s.onError, s.error, text, failures)
        assertContrast("${s.name} onErrorContainer", s.onErrorContainer, s.errorContainer, text, failures)
        assertContrast("${s.name} onBackground", s.onBackground, s.background, text, failures)
        assertContrast("${s.name} inverseOnSurface", s.inverseOnSurface, s.inverseSurface, text, failures)
        // Snackbar action text is inversePrimary on inverseSurface.
        assertContrast("${s.name} inversePrimary/inverseSurface", s.inversePrimary, s.inverseSurface, text, failures)
        for ((name, surface) in s.surfaces) {
            assertContrast("${s.name} onSurface/$name", s.onSurface, surface, text, failures)
            assertContrast("${s.name} onSurfaceVariant/$name", s.onSurfaceVariant, surface, text, failures)
            // Codes, text buttons and links are primary text; error messages are error text.
            assertContrast("${s.name} primary/$name", s.primary, surface, text, failures)
            assertContrast("${s.name} error/$name", s.error, surface, text, failures)
            // Text field borders and the countdown in its last seconds are non-text: 3:1.
            assertContrast("${s.name} outline/$name", s.outline, surface, 3.0, failures)
        }
        return failures
    }

    @Test
    fun lightSchemeMeetsWcagAa() {
        val failures = failuresOf(light)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun darkSchemeMeetsWcagAa() {
        val failures = failuresOf(dark)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun everyAvatarLetterMeetsWcagAaOnItsCircle() {
        val failures = mutableListOf<String>()
        (AvatarPalette.light + AvatarPalette.dark).forEachIndexed { i, tone ->
            assertContrast("avatar $i", tone.content, tone.container, 4.5, failures)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun lightAndDarkAvatarListsHaveTheSameLength() {
        assertEquals(AvatarPalette.light.size, AvatarPalette.dark.size)
        assertEquals(8, AvatarPalette.light.size)
    }

    @Test
    fun contrastRatioMatchesTheWcagFormula() {
        assertEquals(21.0, contrastRatio(0xFF000000, 0xFFFFFFFF), 1e-9)
        assertEquals(1.0, contrastRatio(0xFF777777, 0xFF777777), 1e-9)
        // Order does not matter.
        assertEquals(contrastRatio(0xFF0B6A63, 0xFFFFFFFF), contrastRatio(0xFFFFFFFF, 0xFF0B6A63), 1e-12)
        // #767676 on white is the well-known 4.54:1 threshold gray.
        assertEquals(4.54, contrastRatio(0xFF767676, 0xFFFFFFFF), 0.01)
    }
}
