package com.auraedge.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.auraedge.app.model.ThemeMode

private val AuraDarkColors = darkColorScheme(
    primary = Color(0xFFB58CFF),
    onPrimary = Color(0xFF1F0A4A),
    primaryContainer = Color(0xFF33205E),
    onPrimaryContainer = Color(0xFFECE0FF),
    secondary = Color(0xFF5EE2FF),
    onSecondary = Color(0xFF002D38),
    secondaryContainer = Color(0xFF123645),
    onSecondaryContainer = Color(0xFFCFF6FF),
    tertiary = Color(0xFFFF7EB6),
    onTertiary = Color(0xFF470826),
    background = Color(0xFF080A11),
    onBackground = Color(0xFFF2F4FA),
    surface = Color(0xFF0E111B),
    onSurface = Color(0xFFF2F4FA),
    surfaceVariant = Color(0xFF181C2B),
    onSurfaceVariant = Color(0xFF9EA6BC),
    surfaceContainerLowest = Color(0xFF06080E),
    surfaceContainerLow = Color(0xFF10131F),
    surfaceContainer = Color(0xFF151927),
    surfaceContainerHigh = Color(0xFF1D2234),
    surfaceContainerHighest = Color(0xFF262C42),
    outline = Color(0xFF363E57),
    outlineVariant = Color(0xFF23283B)
)

private val AuraLightColors = lightColorScheme(
    primary = Color(0xFF6B46E5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEAE3FF),
    onPrimaryContainer = Color(0xFF210E66),
    secondary = Color(0xFF007EA7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5F3FF),
    onSecondaryContainer = Color(0xFF002736),
    tertiary = Color(0xFFD63983),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F6FA),
    onBackground = Color(0xFF121521),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121521),
    surfaceVariant = Color(0xFFE9ECF5),
    onSurfaceVariant = Color(0xFF565E73),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F9FD),
    surfaceContainer = Color(0xFFF1F3F9),
    surfaceContainerHigh = Color(0xFFE9ECF5),
    surfaceContainerHighest = Color(0xFFE0E4F0),
    outline = Color(0xFFBDC4D6),
    outlineVariant = Color(0xFFE1E5F0)
)

private val AuraTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun AuraEdgeTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context).copy(
                background = Color(0xFF080A11),
                surfaceContainer = Color(0xFF141825),
                surfaceContainerHigh = Color(0xFF1C2132)
            ) else dynamicLightColorScheme(context)
        }
        isDark -> AuraDarkColors
        else -> AuraLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuraTypography,
        content = content
    )
}
