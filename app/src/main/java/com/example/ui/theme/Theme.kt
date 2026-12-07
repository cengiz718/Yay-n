package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnElectricCyan,
    primaryContainer = CyanContainer,
    onPrimaryContainer = OnCyanContainer,
    secondary = MintEmerald,
    onSecondary = OnMintEmerald,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = OnEmeraldContainer,
    tertiary = AmberSpark,
    onTertiary = OnAmberSpark,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    error = CoralError,
    onError = OnCoralError,
    errorContainer = CoralErrorContainer,
    onErrorContainer = OnCoralErrorContainer,
    background = ObsidianBg,
    onBackground = SlateText,
    surface = ObsidianSurface,
    onSurface = SlateText,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = SlateTextMuted,
    outline = ObsidianOutline
)

private val LightColorScheme = lightColorScheme(
    primary = DeepCyan,
    onPrimary = OnDeepCyan,
    primaryContainer = LightCyanContainer,
    onPrimaryContainer = OnLightCyanContainer,
    secondary = DeepEmerald,
    onSecondary = OnDeepCyan,
    secondaryContainer = LightEmeraldContainer,
    onSecondaryContainer = OnLightEmeraldContainer,
    tertiary = AmberSpark,
    onTertiary = OnAmberSpark,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    error = CoralError,
    onError = OnDeepCyan,
    background = ArcticBg,
    onBackground = LightText,
    surface = ArcticSurface,
    onSurface = LightText,
    surfaceVariant = ArcticSurfaceHigh,
    onSurfaceVariant = LightTextMuted,
    outline = ArcticOutline
)

val GitVaultShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun GitVaultTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = GitVaultTypography,
        shapes = GitVaultShapes,
        content = content
    )
}
