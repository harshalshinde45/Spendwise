package com.spendwise.app.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    onBack: () -> Unit,
    onUpdateCurrency: (String) -> Unit,
    onUpdateTheme: (String) -> Unit,
    onUpdateNotifications: (Boolean) -> Unit,
    onUpdateDailySummary: (Boolean) -> Unit,
    onUpdateSmsDetection: (Boolean) -> Unit,
    onUpdateNotificationDetection: (Boolean) -> Unit,
    onUpdateBackendUrl: (String) -> Unit,
    onSyncNow: () -> Unit,
    onOpenReview: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    var showSmsConsentDialog by remember { mutableStateOf(false) }
    var serverUrlInput by remember(settings.backendUrl) { mutableStateOf(settings.backendUrl) }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onUpdateSmsDetection(granted)
    }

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
                                Text("Budget & Unusual Spending Alerts", fontWeight = FontWeight.Medium)
                                Text("Local offline alerts at configured thresholds", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

            // Automatic Transaction Detection & Privacy
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Automatic Expense Detection (Optional)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "On-device parsing only. Personal chats, OTPs, and failed payments are strictly ignored. Raw SMS text is never stored or uploaded.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("SMS Transaction Detection", fontWeight = FontWeight.Medium)
                                Text("Requires explicit RECEIVE_SMS consent", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.smsDetectionEnabled,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        showSmsConsentDialog = true
                                    } else {
                                        onUpdateSmsDetection(false)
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
                                Text("Notification-Based Detection", fontWeight = FontWeight.Medium)
                                Text("Play-Store-friendly alternative for whitelisted Bank/UPI apps", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.notificationDetectionEnabled,
                                onCheckedChange = { enable ->
                                    onUpdateNotificationDetection(enable)
                                    if (enable) {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                        }
                                    }
                                }
                            )
                        }

                        OutlinedButton(onClick = onOpenReview, modifier = Modifier.fillMaxWidth()) {
                            Text("Review Pending Detections ($pendingDetectionsCount)")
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
                            label = { Text("Backend API URL") },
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

    if (showSmsConsentDialog) {
        AlertDialog(
            onDismissRequest = { showSmsConsentDialog = false },
            title = { Text("Enable SMS Transaction Detection?") },
            text = {
                Text(
                    "SpendWise can detect eligible bank and UPI transaction alerts locally on your phone and stage them for your confirmation.\n\n" +
                        "• Personal conversations and OTPs are ignored.\n" +
                        "• Raw SMS messages are never stored or uploaded.\n" +
                        "• You can disable this anytime."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSmsConsentDialog = false
                    val alreadyGranted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECEIVE_SMS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (alreadyGranted) {
                        onUpdateSmsDetection(true)
                    } else {
                        smsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
                    }
                }) {
                    Text("Enable SMS Tracking")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSmsConsentDialog = false }) { Text("Maybe Later") }
            }
        )
    }
}
