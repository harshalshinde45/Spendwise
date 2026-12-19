package com.spendwise.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.theme.SpendWiseShapes
import com.spendwise.app.ui.theme.SpendWiseSpacing

private data class OnboardingSlide(
    val icon: ImageVector,
    val badge: String,
    val title: String,
    val description: String,
    val highlights: List<String>
)

private val ONBOARDING_SLIDES = listOf(
    OnboardingSlide(
        icon = Icons.Default.CloudOff,
        badge = "OFFLINE-FIRST LEDGER",
        title = "Clarity over every rupee, even offline.",
        description = "Record expenses, income, budgets, and savings goals instantaneously on-device with AES-256 encrypted storage and automatic cloud sync.",
        highlights = listOf(
            "Instant local persistence in encrypted SQLCipher database",
            "Automatic background sync with conflict safety",
            "Zero dependence on internet connectivity"
        )
    ),
    OnboardingSlide(
        icon = Icons.Default.AutoAwesome,
        badge = "FINANCIAL INTELLIGENCE",
        title = "Know what is safe to spend today.",
        description = "SpendWise combines a deterministic financial engine with specialized AI to forecast budget exhaustion, spot recurring subscriptions, and answer real money questions.",
        highlights = listOf(
            "Daily Safe Spending Allowance calculated offline",
            "Automatic recurring subscription & outlier detection",
            "Data-grounded AI explanations citing verified figures"
        )
    ),
    OnboardingSlide(
        icon = Icons.Default.Shield,
        badge = "PRIVACY BY DESIGN",
        title = "SpendWise tracks your money, not your conversations.",
        description = "Every permission is optional and revocable. Raw SMS or notification text never leaves your device, and you control full data export and deletion anytime.",
        highlights = listOf(
            "Zero personal chats, OTPs, or inbox uploads",
            "Hardware-backed Keystore encryption & optional Biometric Lock",
            "Full Privacy Center with 1-tap export and account deletion"
        )
    )
)

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit
) {
    var page by remember { mutableIntStateOf(0) }
    val slide = ONBOARDING_SLIDES[page]

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(SpendWiseSpacing.xl),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SpendWise",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = onComplete) {
                    Text("Skip")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.lg)) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(SpendWiseShapes.lg)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = slide.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = slide.badge,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary
                )

                Text(
                    text = slide.title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Text(
                    text = slide.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SpendWiseCard {
                    slide.highlights.forEach { bullet ->
                        Text(
                            text = "• $bullet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.lg)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ONBOARDING_SLIDES.indices.forEach { index ->
                        val active = index == page
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (active) 24.dp else 8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline
                                )
                        )
                        if (index < ONBOARDING_SLIDES.lastIndex) {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }

                Button(
                    onClick = {
                        if (page < ONBOARDING_SLIDES.lastIndex) {
                            page++
                        } else {
                            onComplete()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = SpendWiseShapes.md
                ) {
                    Text(if (page < ONBOARDING_SLIDES.lastIndex) "Continue" else "Get Started")
                }
            }
        }
    }
}
