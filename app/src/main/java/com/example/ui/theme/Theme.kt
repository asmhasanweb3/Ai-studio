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

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioCobaltDark,
    onPrimary = StudioOnCobaltDark,
    primaryContainer = StudioCobaltContainerDark,
    onPrimaryContainer = StudioOnCobaltContainerDark,
    secondary = StudioCyanDark,
    onSecondary = StudioOnCyanDark,
    secondaryContainer = StudioCyanContainerDark,
    onSecondaryContainer = StudioOnCyanContainerDark,
    tertiary = StudioAmberDark,
    onTertiary = Color(0xFF281800),
    tertiaryContainer = StudioAmberContainerDark,
    onTertiaryContainer = StudioOnAmberContainerDark,
    background = StudioBgDark,
    onBackground = Color(0xFFE6EDF9),
    surface = StudioSurfaceDark,
    onSurface = Color(0xFFE6EDF9),
    surfaceVariant = StudioSurfaceVariantDark,
    onSurfaceVariant = Color(0xFF9EB0CF),
    surfaceContainerLowest = Color(0xFF070B14),
    surfaceContainerLow = Color(0xFF0D1526),
    surfaceContainer = StudioSurfaceDark,
    surfaceContainerHigh = StudioSurfaceVariantDark,
    surfaceContainerHighest = StudioSurfaceElevatedDark,
    outline = StudioOutlineDark,
    outlineVariant = Color(0xFF22304D),
    error = StudioErrorDark,
    onError = Color(0xFF450A0A)
)

private val StudioLightColorScheme = lightColorScheme(
    primary = StudioCobaltLight,
    onPrimary = StudioOnCobaltLight,
    primaryContainer = StudioCobaltContainerLight,
    onPrimaryContainer = StudioOnCobaltContainerLight,
    secondary = StudioCyanLight,
    onSecondary = StudioOnCyanLight,
    secondaryContainer = StudioCyanContainerLight,
    onSecondaryContainer = StudioOnCyanContainerLight,
    tertiary = StudioAmberLight,
    onTertiary = Color.White,
    tertiaryContainer = StudioAmberContainerLight,
    onTertiaryContainer = StudioOnAmberContainerLight,
    background = StudioBgLight,
    onBackground = Color(0xFF0F172A),
    surface = StudioSurfaceLight,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = StudioSurfaceVariantLight,
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F5FB),
    surfaceContainer = Color(0xFFEBF0F9),
    surfaceContainerHigh = Color(0xFFE3EAF6),
    surfaceContainerHighest = Color(0xFFD9E2F2),
    outline = StudioOutlineLight,
    outlineVariant = Color(0xFFDCE4F2),
    error = StudioErrorLight,
    onError = Color.White
)

private val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AIStudioTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> StudioDarkColorScheme
        else -> StudioLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
