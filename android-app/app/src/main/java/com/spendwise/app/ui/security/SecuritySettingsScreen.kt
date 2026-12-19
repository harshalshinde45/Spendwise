package com.spendwise.app.ui.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.preferences.UserSettings
import com.spendwise.app.data.remote.AuditEventDto
import com.spendwise.app.data.remote.SessionItemDto
import com.spendwise.app.security.BiometricLockManager
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.components.SpendWiseStatusChip
import com.spendwise.app.ui.components.SpendWiseSubScreenHeader
import com.spendwise.app.ui.theme.CrimsonDanger
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.SpendWiseShapes
import com.spendwise.app.ui.theme.SpendWiseSpacing

@Composable
fun SecuritySettingsScreen(
    settings: UserSettings,
    sessions: List<SessionItemDto>,
    auditEvents: List<AuditEventDto>,
    securityMessage: String?,
    onBack: () -> Unit,
    onRefreshSecurityData: () -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleScreenSecurity: (Boolean) -> Unit,
    onRevokeSession: (String) -> Unit,
    onLogoutAllDevices: () -> Unit
) {
    val context = LocalContext.current
    val biometricSupported = BiometricLockManager.canAuthenticate(context)

    LaunchedEffect(Unit) {
        onRefreshSecurityData()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpendWiseSpacing.lg)
    ) {
        SpendWiseSubScreenHeader(
            title = "Security Settings",
            subtitle = "Encryption, app lock & active device sessions",
            onBack = onBack,
            trailing = {
                IconButton(onClick = onRefreshSecurityData) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh security status")
                }
            }
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.md)) {
            item {
                SpendWiseCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Hardware-Backed Local Encryption Active", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Your Room ledger is encrypted at rest using SQLCipher AES-256 with an Android Keystore-wrapped 256-bit key. Authentication tokens use fail-closed EncryptedSharedPreferences.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            item {
                SpendWiseCard {
                    Text("Device Protection", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Biometric / Device PIN Lock", fontWeight = FontWeight.Medium)
                            }
                            Text(
                                text = if (biometricSupported) "Require fingerprint, face, or PIN whenever returning to SpendWise" else "Set a screen lock in Android Settings to enable",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.biometricLockEnabled,
                            enabled = biometricSupported || settings.biometricLockEnabled,
                            onCheckedChange = onToggleBiometricLock
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Block Screenshots & Recents Preview", fontWeight = FontWeight.Medium)
                            Text(
                                text = "Applies Android FLAG_SECURE to prevent accidental captures of financial balances",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = settings.screenSecurityEnabled, onCheckedChange = onToggleScreenSecurity)
                    }
                }
            }

            item {
                SpendWiseCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Active Device Sessions (${sessions.size})", style = MaterialTheme.typography.titleMedium)
                        }
                    }

                    if (!securityMessage.isNullOrBlank()) {
                        Text(securityMessage, style = MaterialTheme.typography.bodyMedium, color = EmeraldPositive)
                    }

                    if (sessions.isEmpty()) {
                        Text(
                            text = "Connect to the internet and tap refresh to view active web & mobile sessions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        sessions.forEach { s ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${s.clientType.uppercase()} • ${s.deviceId.take(18)}", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "Issued: ${s.createdAt.take(10)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(onClick = { onRevokeSession(s.familyId) }, shape = SpendWiseShapes.sm) {
                                    Text("Revoke", color = CrimsonDanger)
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onLogoutAllDevices,
                        modifier = Modifier.fillMaxWidth(),
                        shape = SpendWiseShapes.md,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                    ) {
                        Text("Revoke All Active Sessions")
                    }
                }
            }

            if (auditEvents.isNotEmpty()) {
                item {
                    Text("Recent Security Activity", style = MaterialTheme.typography.titleMedium)
                }
                items(auditEvents.take(10)) { ev ->
                    SpendWiseCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(ev.eventType.replace('_', ' '), fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${ev.clientType.uppercase()} • ${ev.createdAt.take(19).replace('T', ' ')}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SpendWiseStatusChip(
                                label = ev.outcome.uppercase(),
                                tint = if (ev.outcome == "success") EmeraldPositive else CrimsonDanger
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(60.dp)) }
        }
    }
}
