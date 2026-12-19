package com.spendwise.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// SpendWise Executive Palette — Raw Sienna • Vandyke Brown • Deep Indigo
val RawSienna = Color(0xFFBB7125)
val RawSiennaLight = Color(0xFFD68E3F)
val VandykeBrown = Color(0xFF4B3317)
val DeepIndigo = Color(0xFF051230)
val DeepIndigoSurface = Color(0xFF0B1C42)
val DeepIndigoDarkBg = Color(0xFF040D22)
val IvoryBg = Color(0xFFF6F4EF)
val WarmBorder = Color(0xFFE5DFD5)
val DarkBorder = Color(0xFF1A2C56)
val EmeraldPositive = Color(0xFF1E8E61)
val EmeraldPositiveLight = Color(0xFF45C48D)
val CrimsonDanger = Color(0xFFC83E3B)
val CrimsonDangerLight = Color(0xFFEF6B68)

private val LightColorScheme = lightColorScheme(
    primary = RawSienna,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFAF2E6),
    onPrimaryContainer = VandykeBrown,
    secondary = DeepIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDF2FA),
    onSecondaryContainer = DeepIndigo,
    tertiary = VandykeBrown,
    onTertiary = Color.White,
    background = IvoryBg,
    onBackground = DeepIndigo,
    surface = Color.White,
    onSurface = DeepIndigo,
    surfaceVariant = Color(0xFFEFECE5),
    onSurfaceVariant = Color(0xFF5A5147),
    outline = WarmBorder,
    error = CrimsonDanger,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = RawSiennaLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF332110),
    onPrimaryContainer = Color(0xFFF3D5B0),
    secondary = Color(0xFF8BB4F6),
    onSecondary = DeepIndigo,
    secondaryContainer = Color(0xFF11244F),
    onSecondaryContainer = Color(0xFFE2ECFF),
    tertiary = Color(0xFFD4A777),
    onTertiary = Color(0xFF2B1C0B),
    background = DeepIndigoDarkBg,
    onBackground = Color(0xFFF6F2EA),
    surface = DeepIndigoSurface,
    onSurface = Color(0xFFF6F2EA),
    surfaceVariant = Color(0xFF11234A),
    onSurfaceVariant = Color(0xFFA6B2CC),
    outline = DarkBorder,
    error = CrimsonDangerLight,
    onError = DeepIndigo
)

private val SpendWiseTypography = Typography(
    headlineLarge = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

@Composable
fun SpendWiseTheme(
    themeMode: String = "SYSTEM",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = SpendWiseTypography,
        content = content
    )
}
