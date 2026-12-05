package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SentinelExtendedColors(
    val panelBorder: Color = PanelBorder,
    val gridLine: Color = SubtleGridLine,
    val emeraldSafe: Color = EmeraldSafe,
    val emeraldContainer: Color = EmeraldContainer,
    val amberWarning: Color = AmberWarning,
    val amberContainer: Color = AmberContainer,
    val crimsonCritical: Color = CrimsonCritical,
    val crimsonContainer: Color = CrimsonContainer,
    val aiViolet: Color = AiViolet,
    val aiVioletContainer: Color = AiVioletContainer,
    val textMuted: Color = TextMuted
)

val LocalSentinelColors = staticCompositionLocalOf { SentinelExtendedColors() }

private val SentinelDarkColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = CyberCyanContainer,
    onPrimaryContainer = CyberCyan,
    secondary = EmeraldSafe,
    onSecondary = ObsidianVoid,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldSafe,
    tertiary = AiViolet,
    onTertiary = ObsidianVoid,
    tertiaryContainer = AiVioletContainer,
    onTertiaryContainer = AiViolet,
    error = CrimsonCritical,
    onError = TextPrimary,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonCritical,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = TacticalSlate,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedPanel,
    onSurfaceVariant = TextSecondary,
    outline = PanelBorder,
    outlineVariant = SubtleGridLine
)

private val SentinelShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SentinelTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalSentinelColors provides SentinelExtendedColors()) {
        MaterialTheme(
            colorScheme = SentinelDarkColorScheme,
            typography = SentinelTypography,
            shapes = SentinelShapes,
            content = content
        )
    }
}
