package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage

private val SaathiLightColorScheme = lightColorScheme(
    primary = SaathiNavy,
    onPrimary = Color.White,
    primaryContainer = SaathiNavyContainer,
    onPrimaryContainer = SaathiOnNavyContainer,
    secondary = SaathiTeal,
    onSecondary = Color.White,
    secondaryContainer = SaathiTealContainer,
    onSecondaryContainer = SaathiOnTealContainer,
    tertiary = SaathiGreen,
    onTertiary = Color.White,
    tertiaryContainer = SaathiGreenSoft,
    onTertiaryContainer = SaathiOnGreenSoft,
    error = SaathiRed,
    onError = Color.White,
    errorContainer = SaathiRedSoft,
    onErrorContainer = SaathiOnRedSoft,
    background = SaathiCanvas,
    onBackground = SaathiTextPrimary,
    surface = SaathiSurface,
    onSurface = SaathiTextPrimary,
    surfaceVariant = SaathiSurfaceMuted,
    onSurfaceVariant = SaathiTextSecondary,
    outline = SaathiOutline,
    outlineVariant = Color(0xFFE2E8F0),
)

private val SaathiDarkColorScheme = darkColorScheme(
    primary = SaathiTealBright,
    onPrimary = SaathiNavyDeep,
    primaryContainer = SaathiDarkSurfaceHigh,
    onPrimaryContainer = SaathiDarkTextPrimary,
    secondary = Color(0xFF5EEAD4),
    onSecondary = SaathiNavyDeep,
    secondaryContainer = Color(0xFF103F3C),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFF86EFAC),
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = Color(0xFFDCFCE7),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    background = SaathiDarkCanvas,
    onBackground = SaathiDarkTextPrimary,
    surface = SaathiDarkSurface,
    onSurface = SaathiDarkTextPrimary,
    surfaceVariant = SaathiDarkSurfaceHigh,
    onSurfaceVariant = SaathiDarkTextSecondary,
    outline = SaathiDarkOutline,
    outlineVariant = Color(0xFF21374F),
)

val SaathiShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TechSaathiTheme(
    language: AppLanguage = AppLanguage.ENGLISH,
    largeText: Boolean = false,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) SaathiDarkColorScheme else SaathiLightColorScheme
    val typography = buildSaathiTypography(language = language, largeText = largeText)

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = SaathiShapes,
        content = content,
    )
}
