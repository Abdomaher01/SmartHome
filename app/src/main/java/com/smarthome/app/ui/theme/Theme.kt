package com.smarthome.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.smarthome.app.domain.model.AppThemeStyle

private val CyberNavyColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = Color(0xFF001C24),
    primaryContainer = Color(0xFF09394C),
    onPrimaryContainer = Color(0xFFB3F6FF),
    secondary = ElectricBlue,
    onSecondary = Color(0xFF03142E),
    secondaryContainer = Color(0xFF122E63),
    onSecondaryContainer = Color(0xFFD1E4FF),
    tertiary = SubtlePurple,
    onTertiary = Color(0xFF1B0742),
    tertiaryContainer = Color(0xFF2F1D5C),
    onTertiaryContainer = Color(0xFFE7DAFF),
    background = DeepNavy,
    onBackground = TextPrimary,
    surface = GlassSurface,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = Color(0xFF0C1426),
    surfaceContainer = GlassSurface,
    surfaceContainerHigh = GlassSurfaceHigh,
    surfaceContainerHighest = Color(0xFF1E2E50),
    outline = GlassBorder,
    outlineVariant = Color(0xFF213358),
    error = StatusError,
    onError = Color(0xFF2B0004),
    errorContainer = Color(0xFF4D1419),
    onErrorContainer = Color(0xFFFFD8D8)
)

private val VoidOledColorScheme = CyberNavyColorScheme.copy(
    primary = NeonCyan,
    onPrimary = Color(0xFF001A21),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF4F7FF),
    surface = Color(0xFF0C111E),
    onSurface = Color(0xFFF4F7FF),
    surfaceVariant = Color(0xFF151E33),
    onSurfaceVariant = Color(0xFFC5D0E6),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF070B14),
    surfaceContainer = Color(0xFF0C111E),
    surfaceContainerHigh = Color(0xFF151E33),
    surfaceContainerHighest = Color(0xFF1D2842),
    outline = Color(0xFF2A3B5E),
    outlineVariant = Color(0xFF1B2740)
)

private val VioletPulseColorScheme = CyberNavyColorScheme.copy(
    primary = SoftViolet,
    onPrimary = Color(0xFF1B0A3E),
    primaryContainer = Color(0xFF331F66),
    onPrimaryContainer = Color(0xFFECE2FF),
    secondary = NeonCyan,
    onSecondary = Color(0xFF001C24),
    secondaryContainer = Color(0xFF0D3347),
    onSecondaryContainer = Color(0xFFC2F7FF),
    background = MidnightIndigo,
    onBackground = Color(0xFFF3F0FF),
    surface = Color(0xFF161A38),
    onSurface = Color(0xFFF3F0FF),
    surfaceVariant = Color(0xFF22274F),
    onSurfaceVariant = Color(0xFFCBC6EA),
    surfaceContainerLowest = Color(0xFF070818),
    surfaceContainerLow = Color(0xFF10132B),
    surfaceContainer = Color(0xFF161A38),
    surfaceContainerHigh = Color(0xFF22274F),
    surfaceContainerHighest = Color(0xFF2C3263),
    outline = Color(0xFF3C437A),
    outlineVariant = Color(0xFF282E5C)
)

@Composable
fun SmartHomeTheme(
    themeStyle: AppThemeStyle = AppThemeStyle.CYBER_NAVY,
    content: @Composable () -> Unit
) {
    val scheme = when (themeStyle) {
        AppThemeStyle.CYBER_NAVY -> CyberNavyColorScheme
        AppThemeStyle.VOID_OLED -> VoidOledColorScheme
        AppThemeStyle.VIOLET_PULSE -> VioletPulseColorScheme
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = Typography,
        content = content
    )
}
