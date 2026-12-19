package com.spendwise.app.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.spendwise.app.data.preferences.UserSettings
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.RawSienna
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    userName: String,
    userEmail: String,
    settings: UserSettings,
    pendingSyncCount: Int,
    pendingDetectionsCount: Int,
    notificationAccessGranted: Boolean,
    scannerTestFeedback: String?,
    onBack: () -> Unit,
    onUpdateCurrency: (String) -> Unit,
    onUpdateTheme: (String) -> Unit,
    onUpdateNotificationDetection: (Boolean) -> Unit,
    onUpdateAutoRecordSpends: (Boolean) -> Unit,
    onRunScannerTest: () -> Unit,
    onUpdateNotifications: (Boolean) -> Unit,
    onUpdateDailySummary: (Boolean) -> Unit,
    onUpdateBackendUrl: (String) -> Unit,
    onSyncNow: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenNotificationsCenter: () -> Unit,
    onOpenPrivacyCenter: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onOpenSyncManagement: () -> Unit,
    onOpenAccountManagement: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var serverUrlInput by remember(settings.backendUrl) { mutableStateOf(settings.backendUrl) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onUpdateNotifications(granted)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Settings", style = MaterialTheme.typography.headlineMedium)
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Core Feature: Automatic Notification Spend Detection
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (notificationAccessGranted && settings.notificationDetectionEnabled) {
                                    Icons.Default.VerifiedUser
                                } else {
                                    Icons.Default.NotificationsActive
                                },
                                contentDescription = null,
                                tint = if (notificationAccessGranted && settings.notificationDetectionEnabled) EmeraldPositive else RawSienna
                            )
                            Text("Automatic Notification Scanner", style = MaterialTheme.typography.titleMedium)
                        }

                        // Live Android OS Notification Access Status Pill
                        Surface(
                            color = if (notificationAccessGranted) {
                                EmeraldPositive.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (notificationAccessGranted) Icons.Default.VerifiedUser else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (notificationAccessGranted) EmeraldPositive else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = if (notificationAccessGranted) {
                                        "Android Notification Access is GRANTED. Incoming GPay, PhonePe, Paytm, bank & SMS debit notifications are monitored on-device."
                                    } else {
                                        "Android Notification Access is OFF. Tap 'Grant Notification Access' below so SpendWise can automatically record daily spends."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (notificationAccessGranted) EmeraldPositive else MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Enable Notification Scanning", fontWeight = FontWeight.Medium)
                                Text(
                                    "Detects UPI, bank, card & SMS alerts locally; ignores OTPs & chats",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.notificationDetectionEnabled,
                                onCheckedChange = onUpdateNotificationDetection
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-Record Spends Immediately", fontWeight = FontWeight.Medium)
                                Text(
                                    "ON: saves directly to Transactions & syncs. OFF: stages in Review Queue",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.autoRecordDetectedSpends,
                                onCheckedChange = onUpdateAutoRecordSpends
                            )
                        }

                        Button(
                            onClick = {
                                val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                if (notificationAccessGranted) {
                                    "Manage Android Notification Access"
                                } else {
                                    "Grant Notification Access"
                                }
                            )
                        }

                        if (!notificationAccessGranted) {
                            OutlinedButton(
                                onClick = {
                                    val appInfoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.fromParts("package", context.packageName, null)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(appInfoIntent) }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Android 13+ Grayed Out? Open App Info (⋮ → Allow restricted)")
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onRunScannerTest,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Test Scanner (₹149)")
                            }
                            OutlinedButton(
                                onClick = onOpenReview,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Review ($pendingDetectionsCount)")
                            }
                        }

                        if (!scannerTestFeedback.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = scannerTestFeedback,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Hub Navigation to Dedicated Privacy, Security, Sync, Notifications & Account Screens
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Control Centers", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenPrivacyCenter, modifier = Modifier.weight(1f)) {
                                Text("Privacy Center")
                            }
                            OutlinedButton(onClick = onOpenSecuritySettings, modifier = Modifier.weight(1f)) {
                                Text("Security & Lock")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenSyncManagement, modifier = Modifier.weight(1f)) {
                                Text("Sync Manager")
                            }
                            OutlinedButton(onClick = onOpenAccountManagement, modifier = Modifier.weight(1f)) {
                                Text("Account & Data")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenNotificationsCenter, modifier = Modifier.weight(1f)) {
                                Text("Alerts Center")
                            }
                            OutlinedButton(onClick = onOpenGoals, modifier = Modifier.weight(1f)) {
                                Text("Savings Goals")
                            }
                        }
                        OutlinedButton(onClick = onOpenSubscriptions, modifier = Modifier.fillMaxWidth()) {
                            Text("Subscriptions & Recurring Bills")
                        }
                    }
                }
            }

            // User Profile
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Account Profile", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(userName.ifBlank { "SpendWise Member" }, style = MaterialTheme.typography.titleLarge)
                        Text(userEmail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Currency & Appearance
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Currency (Default: INR ₹)", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("INR" to "₹ INR", "USD" to "$ USD", "EUR" to "€ EUR", "GBP" to "£ GBP").forEach { (code, label) ->
                                FilterChip(
                                    selected = settings.currencyCode == code,
                                    onClick = { onUpdateCurrency(code) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Text("Theme", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("SYSTEM", "LIGHT", "DARK").forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdateTheme(mode) },
                                    label = { Text(mode.lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                    }
                }
            }

            // Notifications
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Notifications & Alerts", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Budget & Auto-Record Alerts", fontWeight = FontWeight.Medium)
                                Text("Local offline alerts & spend capture confirmations", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.notificationsEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onUpdateNotifications(enabled)
                                    }
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Daily Expense Summary", fontWeight = FontWeight.Medium)
                                Text("Once-daily recap of today's spending", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.dailySummaryEnabled,
                                onCheckedChange = onUpdateDailySummary
                            )
                        }
                    }
                }
            }

            // Synchronization Settings
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Synchronization & Server", style = MaterialTheme.typography.titleMedium)
                        val lastSyncLabel = if (settings.lastSyncTimestamp > 0L) {
                            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(settings.lastSyncTimestamp))
                        } else "Never synced yet"
                        Text("Last synced: $lastSyncLabel • Pending queue: $pendingSyncCount", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        OutlinedTextField(
                            value = serverUrlInput,
                            onValueChange = { serverUrlInput = it },
                            label = { Text("HTTPS Backend API URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onUpdateBackendUrl(serverUrlInput) }, modifier = Modifier.weight(1f)) {
                                Text("Save URL")
                            }
                            Button(onClick = onSyncNow, modifier = Modifier.weight(1f)) {
                                Text("Sync Now")
                            }
                        }
                    }
                }
            }

            // Safe Logout
            item {
                OutlinedButton(
                    onClick = onLogout,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text("  Sign Out Safely", color = MaterialTheme.colorScheme.error)
                }
            }

            item { Spacer(modifier = Modifier.height(40.dp)) }
        }
    }
}
