package com.example.ui.theme

import android.app.Activity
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

/**
 * Available appearance themes for Safa Browser.
 * Defaults to [PURE_WHITE] (spotless white background with crisp black text).
 */
enum class SafaThemeOption(
    val storageKey: String,
    val isDark: Boolean
) {
    PURE_WHITE(storageKey = "pure_white", isDark = false),
    EMERALD_LIGHT(storageKey = "emerald_light", isDark = false),
    WARM_SEPIA(storageKey = "warm_sepia", isDark = false),
    MIDNIGHT_DARK(storageKey = "midnight_dark", isDark = true);

    companion object {
        fun fromStorageKey(key: String?): SafaThemeOption {
            return entries.firstOrNull { it.storageKey == key } ?: PURE_WHITE
        }
    }
}

private val SafaPureWhiteColorScheme = lightColorScheme(
    primary = SafaPureBlack,
    onPrimary = SafaPureWhite,
    primaryContainer = SafaPureWhiteSoft,
    onPrimaryContainer = SafaPureBlack,
    secondary = SafaPureBlackSoft,
    onSecondary = SafaPureWhite,
    secondaryContainer = SafaPureWhiteSoft,
    onSecondaryContainer = SafaPureBlack,
    tertiary = SafaPureWhiteBronze,
    onTertiary = SafaPureWhite,
    tertiaryContainer = SafaPureWhiteAmberBg,
    onTertiaryContainer = SafaPureBlack,
    background = SafaPureWhite,
    onBackground = SafaPureBlack,
    surface = SafaPureWhite,
    onSurface = SafaPureBlack,
    surfaceVariant = SafaPureWhiteSoft,
    onSurfaceVariant = SafaPureBlackSoft,
    surfaceContainerLowest = SafaPureWhite,
    surfaceContainerLow = SafaPureWhite,
    surfaceContainer = SafaPureWhiteSoft,
    surfaceContainerHigh = SafaPureWhiteElevated,
    surfaceContainerHighest = SafaPureWhiteElevated,
    outline = SafaPureBlackOutlineStrong,
    outlineVariant = SafaPureBlackOutline,
    error = SafaError,
    onError = SafaPureWhite,
    errorContainer = SafaErrorContainer,
    onErrorContainer = SafaOnErrorContainer
)

private val SafaEmeraldLightColorScheme = lightColorScheme(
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

private val SafaSepiaColorScheme = lightColorScheme(
    primary = SafaSepiaPrimary,
    onPrimary = SafaSepiaSurface,
    primaryContainer = SafaSepiaContainer,
    onPrimaryContainer = SafaSepiaInk,
    secondary = SafaSepiaInkMuted,
    onSecondary = SafaSepiaSurface,
    secondaryContainer = SafaSepiaSurfaceSoft,
    onSecondaryContainer = SafaSepiaInk,
    tertiary = SafaSepiaPrimary,
    onTertiary = SafaSepiaSurface,
    tertiaryContainer = SafaSepiaContainer,
    onTertiaryContainer = SafaSepiaInk,
    background = SafaSepiaBg,
    onBackground = SafaSepiaInk,
    surface = SafaSepiaSurface,
    onSurface = SafaSepiaInk,
    surfaceVariant = SafaSepiaSurfaceSoft,
    onSurfaceVariant = SafaSepiaInkMuted,
    surfaceContainerLowest = SafaSepiaSurface,
    surfaceContainerLow = SafaSepiaBg,
    surfaceContainer = SafaSepiaSurfaceSoft,
    surfaceContainerHigh = SafaSepiaSurfaceElevated,
    surfaceContainerHighest = SafaSepiaContainer,
    outline = SafaSepiaOutlineStrong,
    outlineVariant = SafaSepiaOutline,
    error = SafaError,
    onError = SafaSepiaSurface,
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
    themeOption: SafaThemeOption = SafaThemeOption.PURE_WHITE,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeOption) {
        SafaThemeOption.PURE_WHITE -> SafaPureWhiteColorScheme
        SafaThemeOption.EMERALD_LIGHT -> SafaEmeraldLightColorScheme
        SafaThemeOption.WARM_SEPIA -> SafaSepiaColorScheme
        SafaThemeOption.MIDNIGHT_DARK -> SafaDarkColorScheme
    }
    val useLightBars = !themeOption.isDark
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = useLightBars
                controller.isAppearanceLightNavigationBars = useLightBars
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
