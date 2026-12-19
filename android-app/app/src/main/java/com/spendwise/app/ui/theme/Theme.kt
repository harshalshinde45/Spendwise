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

// Semantic & Botanical Wealth color exports (preserving existing symbol names cleanly)
val ForestDeep = SpendWiseColors.ForestDeep
val ForestMid = SpendWiseColors.ForestMid
val ForestAccent = SpendWiseColors.ForestAccent
val AntiqueGold = SpendWiseColors.AntiqueGold
val AntiqueGoldLight = SpendWiseColors.AntiqueGoldLight
val IvoryBg = SpendWiseColors.WarmIvory
val WarmBorder = SpendWiseColors.HairlineLight
val DarkBorder = SpendWiseColors.HairlineDark
val EmeraldPositive = SpendWiseColors.Positive
val EmeraldPositiveLight = SpendWiseColors.PositiveLight
val AmberWarning = SpendWiseColors.Warning
val AmberWarningLight = SpendWiseColors.WarningLight
val CrimsonDanger = SpendWiseColors.Danger
val CrimsonDangerLight = SpendWiseColors.DangerLight

// Compatibility aliases mapped cleanly onto the Deep Forest Green / Charcoal / Antique Gold system
val RawSienna = SpendWiseColors.ForestAccent
val RawSiennaLight = SpendWiseColors.AntiqueGoldLight
val VandykeBrown = SpendWiseColors.ForestMid
val DeepIndigo = SpendWiseColors.ForestDeep

private val LightColorScheme = lightColorScheme(
    primary = SpendWiseColors.ForestDeep,
    onPrimary = Color.White,
    primaryContainer = SpendWiseColors.ForestTintLight,
    onPrimaryContainer = SpendWiseColors.ForestDeep,
    secondary = SpendWiseColors.NeutralCharcoal,
    onSecondary = Color.White,
    secondaryContainer = SpendWiseColors.WarmStone,
    onSecondaryContainer = SpendWiseColors.NeutralCharcoal,
    tertiary = SpendWiseColors.AntiqueGold,
    onTertiary = Color.White,
    background = SpendWiseColors.WarmIvory,
    onBackground = SpendWiseColors.NeutralCharcoal,
    surface = SpendWiseColors.AlabasterSurface,
    onSurface = SpendWiseColors.NeutralCharcoal,
    surfaceVariant = SpendWiseColors.WarmStone,
    onSurfaceVariant = SpendWiseColors.SecondarySlate,
    outline = SpendWiseColors.HairlineLight,
    error = SpendWiseColors.Danger,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = SpendWiseColors.ForestSoftDark,
    onPrimary = SpendWiseColors.ObsidianBg,
    primaryContainer = SpendWiseColors.ForestTintDark,
    onPrimaryContainer = SpendWiseColors.WarmSandText,
    secondary = SpendWiseColors.WarmSandText,
    onSecondary = SpendWiseColors.ObsidianBg,
    secondaryContainer = SpendWiseColors.ElevatedDark,
    onSecondaryContainer = SpendWiseColors.WarmSandText,
    tertiary = SpendWiseColors.AntiqueGoldLight,
    onTertiary = SpendWiseColors.ObsidianBg,
    background = SpendWiseColors.ObsidianBg,
    onBackground = SpendWiseColors.WarmSandText,
    surface = SpendWiseColors.SlateSurfaceDark,
    onSurface = SpendWiseColors.WarmSandText,
    surfaceVariant = SpendWiseColors.ElevatedDark,
    onSurfaceVariant = SpendWiseColors.MutedSandText,
    outline = SpendWiseColors.HairlineDark,
    error = SpendWiseColors.DangerLight,
    onError = SpendWiseColors.ObsidianBg
)

private val SpendWiseTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontFeatureSettings = "tnum"
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum"
    )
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
