package com.spendwise.app.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.preferences.UserSettings
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.components.SpendWiseStatusChip
import com.spendwise.app.ui.components.SpendWiseSubScreenHeader
import com.spendwise.app.ui.theme.AmberWarning
import com.spendwise.app.ui.theme.CrimsonDanger
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.SpendWiseShapes
import com.spendwise.app.ui.theme.SpendWiseSpacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncManagementScreen(
    settings: UserSettings,
    pendingSyncCount: Int,
    failedSyncCount: Int,
    totalLocalTransactions: Int,
    totalLocalGoals: Int,
    totalLocalSubscriptions: Int,
    onBack: () -> Unit,
    onSaveBackendUrl: (String) -> Unit,
    onSyncNow: () -> Unit
) {
    var urlInput by remember(settings.backendUrl) { mutableStateOf(settings.backendUrl) }
    val lastSyncText = if (settings.lastSyncTimestamp > 0L) {
        SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault()).format(Date(settings.lastSyncTimestamp))
    } else "Not yet synchronized"

    val (statusLabel, statusTint, statusIcon) = when {
        failedSyncCount > 0 -> Triple("$failedSyncCount Item(s) Failed", CrimsonDanger, Icons.Default.CloudOff)
        pendingSyncCount > 0 -> Triple("$pendingSyncCount Waiting Sync", AmberWarning, Icons.Default.CloudSync)
        else -> Triple("All Records Synchronized", EmeraldPositive, Icons.Default.CloudDone)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpendWiseSpacing.lg)
    ) {
        SpendWiseSubScreenHeader(
            title = "Synchronization",
            subtitle = "Offline-first Room queue & HTTPS cloud sync",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.md)
        ) {
            SpendWiseCard {
                SpendWiseStatusChip(label = statusLabel, tint = statusTint, icon = statusIcon)
                Text("Last Successful Sync: $lastSyncText", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Encrypted Local Store: $totalLocalTransactions transactions • $totalLocalGoals goals • $totalLocalSubscriptions subscriptions",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onSyncNow,
                    modifier = Modifier.fillMaxWidth(),
                    shape = SpendWiseShapes.md
                ) {
                    Text("Synchronize Now")
                }
            }

            SpendWiseCard {
                Text("HTTPS Backend Endpoint", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("API Base URL (HTTPS required in release)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onSaveBackendUrl(urlInput) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = SpendWiseShapes.md
                ) {
                    Text("Save Backend URL")
                }
            }

            SpendWiseCard {
                Text("Offline-First Guarantees", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "• Every create, edit, and delete is committed to SQLCipher Room first.\n" +
                        "• UUID v4 idempotency keys prevent duplicate records across retries.\n" +
                        "• Soft-delete tombstones ensure deleted items never resurrect.\n" +
                        "• WorkManager retries automatically with exponential backoff whenever connectivity returns.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(60.dp))
        }
    }
}
