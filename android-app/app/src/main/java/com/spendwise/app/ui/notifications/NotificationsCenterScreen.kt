package com.spendwise.app.ui.notifications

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
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.local.entity.NotificationLogEntity
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.components.SpendWiseEmptyState
import com.spendwise.app.ui.components.SpendWiseStatusChip
import com.spendwise.app.ui.components.SpendWiseSubScreenHeader
import com.spendwise.app.ui.theme.AmberWarning
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.SpendWiseSpacing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationsCenterScreen(
    logs: List<NotificationLogEntity>,
    hideNotificationAmounts: Boolean,
    notificationsEnabled: Boolean,
    dailySummaryEnabled: Boolean,
    onBack: () -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit,
    onToggleHideAmounts: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleDailySummary: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpendWiseSpacing.lg)
    ) {
        SpendWiseSubScreenHeader(
            title = "Notifications Center",
            subtitle = "Proactive offline alerts & lockscreen privacy",
            onBack = onBack,
            trailing = {
                if (logs.isNotEmpty()) {
                    IconButton(onClick = onMarkAllRead) {
                        Icon(Icons.Default.DoneAll, contentDescription = "Mark all read")
                    }
                }
            }
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.md)) {
            item {
                SpendWiseCard {
                    Text("Notification Controls", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hide Amounts on Lockscreen", fontWeight = FontWeight.Medium)
                            Text(
                                "Prevents sensitive ₹ amounts from appearing in lockscreen previews",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = hideNotificationAmounts, onCheckedChange = onToggleHideAmounts)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Proactive Financial Alerts", fontWeight = FontWeight.Medium)
                            Text("Budget milestones, unusual spend & subscription reminders", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = notificationsEnabled, onCheckedChange = onToggleNotifications)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Daily Spending Recap", fontWeight = FontWeight.Medium)
                            Text("Once-daily evening summary generated locally offline", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = dailySummaryEnabled, onCheckedChange = onToggleDailySummary)
                    }
                }
            }

            if (logs.isEmpty()) {
                item {
                    SpendWiseEmptyState(
                        icon = Icons.Default.NotificationsNone,
                        title = "All Caught Up",
                        message = "Budget threshold warnings, unusual spend alerts, and auto-detected transaction notices will appear here."
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent Alerts (${logs.size})", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = onClearAll) { Text("Clear History") }
                    }
                }
                items(logs, key = { it.id }) { item ->
                    val ts = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(item.createdAt))
                    SpendWiseCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SpendWiseStatusChip(
                                label = item.category,
                                tint = if (item.category == "BUDGET" || item.category == "UNUSUAL") AmberWarning else EmeraldPositive
                            )
                            Text(ts, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                        Text(item.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(60.dp)) }
        }
    }
}
