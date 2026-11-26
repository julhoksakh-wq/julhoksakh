package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

private val NebulaDarkColorScheme = darkColorScheme(
    primary = ElectricPurple,
    onPrimary = Color.White,
    primaryContainer = DeepPurpleContainer,
    onPrimaryContainer = SoftLavender,
    secondary = CobaltBlue,
    onSecondary = Color.White,
    secondaryContainer = DeepBlueContainer,
    onSecondaryContainer = CyanGlow,
    tertiary = CyanGlow,
    onTertiary = NebulaVoid,
    background = NebulaVoid,
    onBackground = TextPrimaryDark,
    surface = NebulaSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = NebulaSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = NebulaVoid,
    surfaceContainerLow = NebulaSurface,
    surfaceContainer = NebulaSurfaceElevated,
    surfaceContainerHigh = NebulaSurfaceBright,
    outline = NebulaOutline,
    outlineVariant = Color(0xFF23284A),
    error = CoralError,
    onError = Color(0xFF3F0B12),
    errorContainer = CoralErrorContainer,
    onErrorContainer = Color(0xFFFEE2E2)
)

private val MidnightBlueColorScheme = darkColorScheme(
    primary = CobaltBlue,
    onPrimary = Color.White,
    primaryContainer = DeepBlueContainer,
    onPrimaryContainer = CyanGlow,
    secondary = VividViolet,
    onSecondary = Color.White,
    secondaryContainer = DeepPurpleContainer,
    onSecondaryContainer = SoftLavender,
    tertiary = CyanGlow,
    onTertiary = MidnightBg,
    background = MidnightBg,
    onBackground = TextPrimaryDark,
    surface = MidnightSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = MidnightElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = MidnightBg,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightElevated,
    surfaceContainerHigh = Color(0xFF1F2C56),
    outline = Color(0xFF2A3B6E),
    outlineVariant = Color(0xFF1D294F),
    error = CoralError,
    onError = Color(0xFF3F0B12),
    errorContainer = CoralErrorContainer,
    onErrorContainer = Color(0xFFFEE2E2)
)

private val MyAiLightColorScheme = lightColorScheme(
    primary = LightPrimaryPurple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF3B0764),
    secondary = LightSecondaryBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFE2E6F5),
    outline = LightOutline,
    outlineVariant = Color(0xFFE5E8F5),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val MyAiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyAiTheme(
    themeMode: ThemeMode = ThemeMode.NEBULA_DARK,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        ThemeMode.NEBULA_DARK -> NebulaDarkColorScheme
        ThemeMode.MIDNIGHT_BLUE -> MidnightBlueColorScheme
        ThemeMode.LIGHT -> MyAiLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = MyAiShapes,
        content = content
    )
}
