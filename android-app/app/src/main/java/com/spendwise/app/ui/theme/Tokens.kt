package com.spendwise.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * SpendWise Botanical Wealth Design System Tokens.
 * Built around Deep Forest Green, Warm Ivory, Neutral Charcoal, and restrained semantic accents.
 */
object SpendWiseColors {
    // Brand Core
    val ForestDeep = Color(0xFF143628)
    val ForestMid = Color(0xFF1F4E3B)
    val ForestAccent = Color(0xFF2E6B52)
    val ForestSoftDark = Color(0xFF62B88E)
    val ForestTintLight = Color(0xFFE7F1EC)
    val ForestTintDark = Color(0xFF172B22)

    // Warm Neutrals (Light)
    val WarmIvory = Color(0xFFF8F6F0)
    val AlabasterSurface = Color(0xFFFFFFFF)
    val WarmStone = Color(0xFFEFECE4)
    val HairlineLight = Color(0xFFE2DDD2)

    // Charcoal Neutrals (Dark & Typography)
    val NeutralCharcoal = Color(0xFF1E201E)
    val SecondarySlate = Color(0xFF5A605C)
    val ObsidianBg = Color(0xFF111412)
    val SlateSurfaceDark = Color(0xFF1A1F1C)
    val ElevatedDark = Color(0xFF232A26)
    val HairlineDark = Color(0xFF2F3833)
    val WarmSandText = Color(0xFFF4F2EC)
    val MutedSandText = Color(0xFFAEB6B1)

    // Restrained Financial Accents & Semantics
    val AntiqueGold = Color(0xFF9A7434)
    val AntiqueGoldLight = Color(0xFFD2AC67)
    val Positive = Color(0xFF1D7A52)
    val PositiveLight = Color(0xFF58C492)
    val Warning = Color(0xFFB57618)
    val WarningLight = Color(0xFFE6B056)
    val Danger = Color(0xFFB53D37)
    val DangerLight = Color(0xFFEA7A74)
}

object SpendWiseSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

object SpendWiseShapes {
    val sm = RoundedCornerShape(10.dp)
    val md = RoundedCornerShape(14.dp)
    val lg = RoundedCornerShape(18.dp)
    val xl = RoundedCornerShape(24.dp)
    val pill = RoundedCornerShape(999.dp)
}

object SpendWiseElevation {
    val flat = 0.dp
    val subtle = 1.dp
    val card = 2.dp
}

object SpendWiseMotion {
    const val fastMs = 180
    const val standardMs = 240
}
