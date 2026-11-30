package io.github.lucateam_wt.tumbler.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColorScheme = lightColorScheme(
    primary = Color(LightTokens.PRIMARY),
    onPrimary = Color(LightTokens.ON_PRIMARY),
    primaryContainer = Color(LightTokens.PRIMARY_CONTAINER),
    onPrimaryContainer = Color(LightTokens.ON_PRIMARY_CONTAINER),
    inversePrimary = Color(LightTokens.INVERSE_PRIMARY),
    secondary = Color(LightTokens.SECONDARY),
    onSecondary = Color(LightTokens.ON_SECONDARY),
    secondaryContainer = Color(LightTokens.SECONDARY_CONTAINER),
    onSecondaryContainer = Color(LightTokens.ON_SECONDARY_CONTAINER),
    tertiary = Color(LightTokens.TERTIARY),
    onTertiary = Color(LightTokens.ON_TERTIARY),
    tertiaryContainer = Color(LightTokens.TERTIARY_CONTAINER),
    onTertiaryContainer = Color(LightTokens.ON_TERTIARY_CONTAINER),
    background = Color(LightTokens.BACKGROUND),
    onBackground = Color(LightTokens.ON_BACKGROUND),
    surface = Color(LightTokens.SURFACE),
    onSurface = Color(LightTokens.ON_SURFACE),
    surfaceVariant = Color(LightTokens.SURFACE_VARIANT),
    onSurfaceVariant = Color(LightTokens.ON_SURFACE_VARIANT),
    surfaceTint = Color(LightTokens.SURFACE_TINT),
    inverseSurface = Color(LightTokens.INVERSE_SURFACE),
    inverseOnSurface = Color(LightTokens.INVERSE_ON_SURFACE),
    error = Color(LightTokens.ERROR),
    onError = Color(LightTokens.ON_ERROR),
    errorContainer = Color(LightTokens.ERROR_CONTAINER),
    onErrorContainer = Color(LightTokens.ON_ERROR_CONTAINER),
    outline = Color(LightTokens.OUTLINE),
    outlineVariant = Color(LightTokens.OUTLINE_VARIANT),
    scrim = Color(LightTokens.SCRIM),
    surfaceBright = Color(LightTokens.SURFACE_BRIGHT),
    surfaceContainer = Color(LightTokens.SURFACE_CONTAINER),
    surfaceContainerHigh = Color(LightTokens.SURFACE_CONTAINER_HIGH),
    surfaceContainerHighest = Color(LightTokens.SURFACE_CONTAINER_HIGHEST),
    surfaceContainerLow = Color(LightTokens.SURFACE_CONTAINER_LOW),
    surfaceContainerLowest = Color(LightTokens.SURFACE_CONTAINER_LOWEST),
    surfaceDim = Color(LightTokens.SURFACE_DIM),
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(DarkTokens.PRIMARY),
    onPrimary = Color(DarkTokens.ON_PRIMARY),
    primaryContainer = Color(DarkTokens.PRIMARY_CONTAINER),
    onPrimaryContainer = Color(DarkTokens.ON_PRIMARY_CONTAINER),
    inversePrimary = Color(DarkTokens.INVERSE_PRIMARY),
    secondary = Color(DarkTokens.SECONDARY),
    onSecondary = Color(DarkTokens.ON_SECONDARY),
    secondaryContainer = Color(DarkTokens.SECONDARY_CONTAINER),
    onSecondaryContainer = Color(DarkTokens.ON_SECONDARY_CONTAINER),
    tertiary = Color(DarkTokens.TERTIARY),
    onTertiary = Color(DarkTokens.ON_TERTIARY),
    tertiaryContainer = Color(DarkTokens.TERTIARY_CONTAINER),
    onTertiaryContainer = Color(DarkTokens.ON_TERTIARY_CONTAINER),
    background = Color(DarkTokens.BACKGROUND),
    onBackground = Color(DarkTokens.ON_BACKGROUND),
    surface = Color(DarkTokens.SURFACE),
    onSurface = Color(DarkTokens.ON_SURFACE),
    surfaceVariant = Color(DarkTokens.SURFACE_VARIANT),
    onSurfaceVariant = Color(DarkTokens.ON_SURFACE_VARIANT),
    surfaceTint = Color(DarkTokens.SURFACE_TINT),
    inverseSurface = Color(DarkTokens.INVERSE_SURFACE),
    inverseOnSurface = Color(DarkTokens.INVERSE_ON_SURFACE),
    error = Color(DarkTokens.ERROR),
    onError = Color(DarkTokens.ON_ERROR),
    errorContainer = Color(DarkTokens.ERROR_CONTAINER),
    onErrorContainer = Color(DarkTokens.ON_ERROR_CONTAINER),
    outline = Color(DarkTokens.OUTLINE),
    outlineVariant = Color(DarkTokens.OUTLINE_VARIANT),
    scrim = Color(DarkTokens.SCRIM),
    surfaceBright = Color(DarkTokens.SURFACE_BRIGHT),
    surfaceContainer = Color(DarkTokens.SURFACE_CONTAINER),
    surfaceContainerHigh = Color(DarkTokens.SURFACE_CONTAINER_HIGH),
    surfaceContainerHighest = Color(DarkTokens.SURFACE_CONTAINER_HIGHEST),
    surfaceContainerLow = Color(DarkTokens.SURFACE_CONTAINER_LOW),
    surfaceContainerLowest = Color(DarkTokens.SURFACE_CONTAINER_LOWEST),
    surfaceDim = Color(DarkTokens.SURFACE_DIM),
)

/** One avatar color as Compose colors: the circle and its letter. */
@Immutable
data class AvatarColors(val container: Color, val content: Color)

private fun List<AvatarTone>.toColors() = map { AvatarColors(Color(it.container), Color(it.content)) }

private val LightAvatarColors = AvatarPalette.light.toColors()
private val DarkAvatarColors = AvatarPalette.dark.toColors()

/** The avatar colors of the current theme (light or dark), in [AvatarPalette] order. */
val LocalAvatarColors = staticCompositionLocalOf { LightAvatarColors }

@Composable
fun TumblerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    CompositionLocalProvider(LocalAvatarColors provides if (darkTheme) DarkAvatarColors else LightAvatarColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content,
        )
    }
}
