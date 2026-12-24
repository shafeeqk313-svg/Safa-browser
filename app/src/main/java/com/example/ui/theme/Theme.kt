package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val SafaLightColorScheme = lightColorScheme(
    primary = SafaEmerald,
    onPrimary = SafaOnEmerald,
    primaryContainer = SafaSageContainer,
    onPrimaryContainer = SafaOnSageContainer,
    secondary = SafaSlate,
    onSecondary = SafaOnEmerald,
    secondaryContainer = SafaSlateContainer,
    onSecondaryContainer = SafaOnSlateContainer,
    tertiary = SafaBronze,
    onTertiary = SafaOnBronze,
    tertiaryContainer = SafaParchmentAmber,
    onTertiaryContainer = SafaOnParchmentAmber,
    background = SafaAlabasterBg,
    onBackground = SafaInk,
    surface = SafaSurfacePure,
    onSurface = SafaInk,
    surfaceVariant = SafaSurfaceSoft,
    onSurfaceVariant = SafaInkMuted,
    surfaceContainerLowest = SafaSurfacePure,
    surfaceContainerLow = SafaAlabasterBg,
    surfaceContainer = SafaSurfaceSoft,
    surfaceContainerHigh = SafaSurfaceElevated,
    surfaceContainerHighest = SafaSageContainer,
    outline = SafaOutlineStrong,
    outlineVariant = SafaOutline,
    error = SafaError,
    onError = SafaOnEmerald,
    errorContainer = SafaErrorContainer,
    onErrorContainer = SafaOnErrorContainer
)

private val SafaDarkColorScheme = darkColorScheme(
    primary = SafaMintDark,
    onPrimary = SafaOnMintDark,
    primaryContainer = SafaPineContainerDark,
    onPrimaryContainer = SafaOnPineContainerDark,
    secondary = SafaMintDark,
    onSecondary = SafaOnMintDark,
    secondaryContainer = SafaNightSurfaceElevated,
    onSecondaryContainer = SafaNightInk,
    tertiary = SafaSandDark,
    onTertiary = SafaOnSandDark,
    tertiaryContainer = SafaUmberContainerDark,
    onTertiaryContainer = SafaOnUmberContainerDark,
    background = SafaNightBg,
    onBackground = SafaNightInk,
    surface = SafaNightSurface,
    onSurface = SafaNightInk,
    surfaceVariant = SafaNightSurfaceSoft,
    onSurfaceVariant = SafaNightInkMuted,
    surfaceContainerLowest = SafaNightBg,
    surfaceContainerLow = SafaNightSurface,
    surfaceContainer = SafaNightSurfaceSoft,
    surfaceContainerHigh = SafaNightSurfaceElevated,
    surfaceContainerHighest = SafaPineContainerDark,
    outline = SafaNightOutlineStrong,
    outlineVariant = SafaNightOutline,
    error = SafaErrorDark,
    onError = SafaErrorContainerDark,
    errorContainer = SafaErrorContainerDark,
    onErrorContainer = SafaOnErrorContainerDark
)

val SafaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun SafaBrowserTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SafaDarkColorScheme else SafaLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SafaTypography,
        shapes = SafaShapes,
        content = content
    )
}
