package io.github.lucateam_wt.tumbler.ui.theme

import kotlin.math.pow

/**
 * The app's own color tokens, as ARGB values. They are used when dynamic color is off or not
 * available (Android 11 and lower); with dynamic color the system scheme replaces them, except
 * for the avatar colors, which never change. Plain Kotlin, so their contrast is checked by JVM
 * tests ([contrastRatio]): text pairs reach at least 4.5:1 (WCAG AA), indicator colors at least
 * 3:1 against the card they are drawn on.
 *
 * The scheme is a deep teal with a warm amber accent on cool neutral surfaces. Depth comes from
 * the surface container steps (tonal color), not from shadows.
 */
internal object LightTokens {
    const val PRIMARY = 0xFF0B6A63
    const val ON_PRIMARY = 0xFFFFFFFF
    const val PRIMARY_CONTAINER = 0xFFBDEDE5
    const val ON_PRIMARY_CONTAINER = 0xFF00201D
    const val INVERSE_PRIMARY = 0xFF8FD5CC
    const val SECONDARY = 0xFF4A635F
    const val ON_SECONDARY = 0xFFFFFFFF
    const val SECONDARY_CONTAINER = 0xFFCCE8E2
    const val ON_SECONDARY_CONTAINER = 0xFF05201C
    const val TERTIARY = 0xFF8A5100
    const val ON_TERTIARY = 0xFFFFFFFF
    const val TERTIARY_CONTAINER = 0xFFFFDCBE
    const val ON_TERTIARY_CONTAINER = 0xFF2C1600
    const val ERROR = 0xFFB3261E
    const val ON_ERROR = 0xFFFFFFFF
    const val ERROR_CONTAINER = 0xFFF9DEDC
    const val ON_ERROR_CONTAINER = 0xFF410E0B
    const val BACKGROUND = 0xFFF6FAF8
    const val ON_BACKGROUND = 0xFF171D1B
    const val SURFACE = 0xFFF6FAF8
    const val ON_SURFACE = 0xFF171D1B
    const val SURFACE_VARIANT = 0xFFDAE5E1
    const val ON_SURFACE_VARIANT = 0xFF3F4946
    const val SURFACE_TINT = PRIMARY
    const val INVERSE_SURFACE = 0xFF2C3230
    const val INVERSE_ON_SURFACE = 0xFFEDF2EF
    const val OUTLINE = 0xFF6F7976
    const val OUTLINE_VARIANT = 0xFFBEC9C5
    const val SCRIM = 0xFF000000
    const val SURFACE_BRIGHT = 0xFFF6FAF8
    const val SURFACE_DIM = 0xFFD6DBD9
    const val SURFACE_CONTAINER_LOWEST = 0xFFFFFFFF
    const val SURFACE_CONTAINER_LOW = 0xFFF0F5F3
    const val SURFACE_CONTAINER = 0xFFEAEFED
    const val SURFACE_CONTAINER_HIGH = 0xFFE4E9E7
    const val SURFACE_CONTAINER_HIGHEST = 0xFFDEE4E1
}

/** Dark counterparts of [LightTokens]. */
internal object DarkTokens {
    const val PRIMARY = 0xFF8FD5CC
    const val ON_PRIMARY = 0xFF003733
    const val PRIMARY_CONTAINER = 0xFF00504A
    const val ON_PRIMARY_CONTAINER = 0xFFABF2E8
    const val INVERSE_PRIMARY = 0xFF0B6A63
    const val SECONDARY = 0xFFB1CCC6
    const val ON_SECONDARY = 0xFF1C3531
    const val SECONDARY_CONTAINER = 0xFF334B47
    const val ON_SECONDARY_CONTAINER = 0xFFCCE8E2
    const val TERTIARY = 0xFFFFB870
    const val ON_TERTIARY = 0xFF4A2800
    const val TERTIARY_CONTAINER = 0xFF693C00
    const val ON_TERTIARY_CONTAINER = 0xFFFFDCBE
    const val ERROR = 0xFFF2B8B5
    const val ON_ERROR = 0xFF601410
    const val ERROR_CONTAINER = 0xFF8C1D18
    const val ON_ERROR_CONTAINER = 0xFFF9DEDC
    const val BACKGROUND = 0xFF0F1513
    const val ON_BACKGROUND = 0xFFDEE4E1
    const val SURFACE = 0xFF0F1513
    const val ON_SURFACE = 0xFFDEE4E1
    const val SURFACE_VARIANT = 0xFF3F4946
    const val ON_SURFACE_VARIANT = 0xFFBEC9C5
    const val SURFACE_TINT = PRIMARY
    const val INVERSE_SURFACE = 0xFFDEE4E1
    const val INVERSE_ON_SURFACE = 0xFF2C3230
    const val OUTLINE = 0xFF95A09C
    const val OUTLINE_VARIANT = 0xFF3F4946
    const val SCRIM = 0xFF000000
    const val SURFACE_BRIGHT = 0xFF353B39
    const val SURFACE_DIM = 0xFF0F1513
    const val SURFACE_CONTAINER_LOWEST = 0xFF0A0F0E
    const val SURFACE_CONTAINER_LOW = 0xFF171D1B
    const val SURFACE_CONTAINER = 0xFF1B2120
    const val SURFACE_CONTAINER_HIGH = 0xFF252B2A
    const val SURFACE_CONTAINER_HIGHEST = 0xFF303634
}

/** One avatar color: the circle ([container]) and its letter ([content]), as ARGB values. */
internal data class AvatarTone(val container: Long, val content: Long)

/**
 * The fixed avatar colors, one list per theme, in the same hue order (teal, blue, indigo, purple,
 * rose, orange, green, sand), so an account keeps its hue when the theme changes. Never reorder or
 * remove entries: [avatarToneIndex] maps accounts to positions in these lists. Every pair has at
 * least 4.5:1 contrast (JVM-tested).
 */
internal object AvatarPalette {
    val light = listOf(
        AvatarTone(0xFFC4ECE6, 0xFF00403B),
        AvatarTone(0xFFD3E3FD, 0xFF0B3A75),
        AvatarTone(0xFFE0E0FF, 0xFF2A2F7A),
        AvatarTone(0xFFEEDCFF, 0xFF4A2370),
        AvatarTone(0xFFFFD9E2, 0xFF6B1D3A),
        AvatarTone(0xFFFFDBC9, 0xFF6A2B00),
        AvatarTone(0xFFD5ECC2, 0xFF23410E),
        AvatarTone(0xFFF0E2BC, 0xFF4A3B00),
    )
    val dark = listOf(
        AvatarTone(0xFF00504A, 0xFFB8F0E8),
        AvatarTone(0xFF1F4A85, 0xFFD6E4FF),
        AvatarTone(0xFF3A3F8F, 0xFFE0E0FF),
        AvatarTone(0xFF5B3480, 0xFFF1DDFF),
        AvatarTone(0xFF7C2A47, 0xFFFFD9E2),
        AvatarTone(0xFF7A3A10, 0xFFFFDBC9),
        AvatarTone(0xFF34521E, 0xFFD5ECC2),
        AvatarTone(0xFF574A10, 0xFFF3E4BE),
    )
}

/** WCAG 2.x relative luminance of an opaque ARGB color (the alpha byte is ignored). */
internal fun relativeLuminance(argb: Long): Double {
    fun channel(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF).toDouble() / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

/** WCAG 2.x contrast ratio of two opaque ARGB colors, from 1.0 (same) to 21.0 (black on white). */
internal fun contrastRatio(a: Long, b: Long): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
}
