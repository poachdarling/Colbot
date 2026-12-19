package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val CobaltDarkColorScheme = darkColorScheme(
    primary = CobaltCyan,
    onPrimary = Color(0xFF021B24),
    primaryContainer = Color(0xFF0E4463),
    onPrimaryContainer = Color(0xFFCFFAFE),
    secondary = CobaltBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF1F3460),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = CobaltSuccess,
    onTertiary = Color(0xFF002418),
    background = CobaltDeepNavy,
    onBackground = CobaltTextPrimary,
    surface = CobaltSurfaceDark,
    onSurface = CobaltTextPrimary,
    surfaceVariant = CobaltSurfaceElevated,
    onSurfaceVariant = CobaltTextSecondary,
    surfaceContainerLowest = Color(0xFF060A14),
    surfaceContainerLow = CobaltSurfaceDark,
    surfaceContainer = CobaltSurfaceElevated,
    surfaceContainerHigh = CobaltSurfaceHigh,
    surfaceContainerHighest = CobaltSurfaceHighest,
    outline = CobaltBorderDark,
    outlineVariant = Color(0xFF28395E),
    error = CobaltDanger,
    onError = Color.White
)

private val CobaltLightColorScheme = lightColorScheme(
    primary = CobaltLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = CobaltLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E6FA),
    onSecondaryContainer = Color(0xFF0F172A),
    tertiary = CobaltSuccess,
    onTertiary = Color.White,
    background = CobaltLightBg,
    onBackground = CobaltLightTextPrimary,
    surface = CobaltLightSurface,
    onSurface = CobaltLightTextPrimary,
    surfaceVariant = CobaltLightSurfaceVar,
    onSurfaceVariant = CobaltLightTextSecondary,
    surfaceContainerLow = CobaltLightSurface,
    surfaceContainer = CobaltLightBg,
    surfaceContainerHigh = CobaltLightSurfaceVar,
    surfaceContainerHighest = CobaltLightSurfaceHigh,
    outline = Color(0xFF94A3B8),
    outlineVariant = Color(0xFFCBD5E1),
    error = CobaltDanger,
    onError = Color.White
)

val CobaltShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun CobaltTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> CobaltDarkColorScheme
        else -> CobaltLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CobaltTypography,
        shapes = CobaltShapes,
        content = content
    )
}
