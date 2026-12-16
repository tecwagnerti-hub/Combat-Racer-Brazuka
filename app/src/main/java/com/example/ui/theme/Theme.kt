package com.example.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NitroBlurDarkScheme = darkColorScheme(
    primary = NeonMagenta,
    onPrimary = TextPrimary,
    secondary = ElectricCyan,
    onSecondary = ObsidianBg,
    tertiary = TurboAmber,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    outline = DividerGlow,
    error = ShuntRed,
    onError = TextPrimary
)

private val NitroBlurShapes = Shapes(
    small = CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp),
    medium = CutCornerShape(topStart = 12.dp, bottomEnd = 12.dp),
    large = CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp)
)

@Composable
fun NitroBlurTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = NitroBlurDarkScheme,
        typography = NitroBlurTypography,
        shapes = NitroBlurShapes,
        content = content
    )
}
