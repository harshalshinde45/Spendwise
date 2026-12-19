package com.spendwise.app.ui.privacy

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.preferences.UserSettings
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.components.SpendWiseStatusChip
import com.spendwise.app.ui.components.SpendWiseSubScreenHeader
import com.spendwise.app.ui.theme.AmberWarning
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.SpendWiseShapes
import com.spendwise.app.ui.theme.SpendWiseSpacing

@Composable
fun PrivacyCenterScreen(
    settings: UserSettings,
    notificationAccessGranted: Boolean,
    exportJsonPayload: String?,
    privacyStatusMessage: String?,
    onBack: () -> Unit,
    onToggleAutoDetection: (Boolean) -> Unit,
    onToggleAiCloud: (Boolean) -> Unit,
    onExportData: () -> Unit,
    onOpenAccountDeletion: () -> Unit,
    onOpenSyncManagement: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpendWiseSpacing.lg)
    ) {
        SpendWiseSubScreenHeader(
            title = "Privacy Center",
            subtitle = "SpendWise tracks your money, not your conversations",
            onBack = onBack
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.md)) {
            item {
                SpendWiseCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Zero Raw Message Uploads", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "• Raw SMS/notification texts are parsed strictly in volatile RAM and discarded immediately.\n" +
                            "• Personal chats, OTPs, collect requests, and promotional messages are ignored.\n" +
                            "• Local financial records are encrypted with SQLCipher AES-256 and excluded from cloud backups.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            item {
                SpendWiseCard {
                    Text("Granted Permissions Audit", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("SMS Inbox Access (RECEIVE_SMS)", style = MaterialTheme.typography.bodyMedium)
                        SpendWiseStatusChip(label = "Not Requested", tint = EmeraldPositive)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Notification Access", style = MaterialTheme.typography.bodyMedium)
                        SpendWiseStatusChip(
                            label = if (notificationAccessGranted) "Granted" else "Off",
                            tint = if (notificationAccessGranted) EmeraldPositive else AmberWarning
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Contacts / Call Logs / Location", style = MaterialTheme.typography.bodyMedium)
                        SpendWiseStatusChip(label = "Never Collected", tint = EmeraldPositive)
                    }
                }
            }

            item {
                SpendWiseCard {
                    Text("Feature & AI Data Controls", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Automatic Transaction Detection", fontWeight = FontWeight.Medium)
                            Text("Disable anytime without losing existing ledger history", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.notificationDetectionEnabled, onCheckedChange = onToggleAutoDetection)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cloud AI Explanations (Gemini)", fontWeight = FontWeight.Medium)
                            Text("Sends only anonymized monthly INR aggregates when you ask a question", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.aiCloudEnabled, onCheckedChange = onToggleAiCloud)
                    }
                }
            }

            item {
                SpendWiseCard {
                    Text("Your Data Rights", style = MaterialTheme.typography.titleMedium)
                    Button(
                        onClick = onExportData,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SpendWiseShapes.md
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Text("  Export All Personal Data (JSON)")
                    }
                    if (!exportJsonPayload.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_SUBJECT, "SpendWise Personal Financial Data Export")
                                    putExtra(Intent.EXTRA_TEXT, exportJsonPayload)
                                }
                                runCatching { context.startActivity(Intent.createChooser(sendIntent, "Save or Share Data Export")) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = SpendWiseShapes.md
                        ) {
                            Text("Share / Save Exported JSON (${exportJsonPayload.length} chars)")
                        }
                    }
                    if (!privacyStatusMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = SpendWiseShapes.sm,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = privacyStatusMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenSyncManagement,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SpendWiseShapes.md
                    ) {
                        Text("Manage Cloud Synchronization")
                    }
                    OutlinedButton(
                        onClick = onOpenAccountDeletion,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SpendWiseShapes.md
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null)
                        Text("  Account & Permanent Deletion")
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(60.dp)) }
        }
    }
}
