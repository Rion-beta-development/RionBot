package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.prefs.ThemeMode

@Immutable
data class RionSemanticColors(
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val border: Color,
    val isDark: Boolean
)

private val DarkSemantic = RionSemanticColors(
    success = EmeraldPulse,
    successContainer = EmeraldContainerDark,
    onSuccessContainer = EmeraldOnDark,
    warning = AmberVolt,
    warningContainer = AmberContainerDark,
    onWarningContainer = AmberOnDark,
    danger = CoralAlert,
    dangerContainer = CoralContainerDark,
    onDangerContainer = CoralOnDark,
    border = ObsidianBorder,
    isDark = true
)

private val LightSemantic = RionSemanticColors(
    success = EmeraldPulse,
    successContainer = EmeraldContainerLight,
    onSuccessContainer = EmeraldOnLight,
    warning = AmberVolt,
    warningContainer = AmberContainerLight,
    onWarningContainer = AmberOnLight,
    danger = CoralAlert,
    dangerContainer = CoralContainerLight,
    onDangerContainer = CoralOnLight,
    border = PaperBorder,
    isDark = false
)

val LocalRionColors = staticCompositionLocalOf { DarkSemantic }

private val DarkColorScheme = darkColorScheme(
    primary = SignalCyan,
    onPrimary = SignalCyanInk,
    primaryContainer = SignalCyanDim,
    onPrimaryContainer = SignalCyan,
    secondary = AmberVolt,
    onSecondary = Color(0xFF2B1B00),
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = AmberOnDark,
    tertiary = EmeraldPulse,
    onTertiary = Color(0xFF002116),
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = EmeraldOnDark,
    background = ObsidianBg,
    onBackground = ObsidianInk,
    surface = ObsidianSurface,
    onSurface = ObsidianInk,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = ObsidianInkMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = Color(0xFF24323E),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1F2A33),
    error = CoralAlert,
    onError = Color.White,
    errorContainer = CoralContainerDark,
    onErrorContainer = CoralOnDark
)

private val LightColorScheme = lightColorScheme(
    primary = DeepTeal,
    onPrimary = DeepTealInk,
    primaryContainer = DeepTealContainer,
    onPrimaryContainer = DeepTealOnContainer,
    secondary = AmberVolt,
    onSecondary = Color.White,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = AmberOnLight,
    tertiary = EmeraldPulse,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainerLight,
    onTertiaryContainer = EmeraldOnLight,
    background = PaperBg,
    onBackground = PaperInk,
    surface = PaperSurface,
    onSurface = PaperInk,
    surfaceVariant = PaperElevated,
    onSurfaceVariant = PaperInkMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = PaperBg,
    surfaceContainer = PaperCard,
    surfaceContainerHigh = PaperElevated,
    surfaceContainerHighest = Color(0xFFDCE6EC),
    outline = PaperBorder,
    outlineVariant = Color(0xFFE3ECF0),
    error = CoralAlert,
    onError = Color.White,
    errorContainer = CoralContainerLight,
    onErrorContainer = CoralOnLight
)

val RionShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RionBotTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val semantics = if (useDark) DarkSemantic else LightSemantic

    CompositionLocalProvider(LocalRionColors provides semantics) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = RionTypography,
            shapes = RionShapes,
            content = content
        )
    }
}
