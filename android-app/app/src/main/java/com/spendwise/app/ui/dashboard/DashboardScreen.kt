package com.spendwise.app.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spendwise.app.BuildConfig
import com.spendwise.app.data.local.entity.SyncStatus
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.local.entity.TransactionType
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.domain.intelligence.FinancialSnapshot
import com.spendwise.app.ui.theme.CrimsonDangerLight
import com.spendwise.app.ui.theme.DeepIndigo
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.EmeraldPositiveLight
import com.spendwise.app.ui.theme.RawSienna
import com.spendwise.app.ui.theme.RawSiennaLight
import com.spendwise.app.ui.theme.VandykeBrown

@Composable
fun DashboardScreen(
    userName: String,
    snapshot: FinancialSnapshot,
    recentTransactions: List<TransactionEntity>,
    currencyCode: String,
    pendingSyncCount: Int,
    failedSyncCount: Int,
    pendingDetectionsCount: Int,
    notificationScannerActive: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenTransactionDetail: (String) -> Unit,
    onOpenAddExpense: () -> Unit,
    onOpenAddIncome: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenBudgets: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            // Month Navigator + Sync Status Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPreviousMonth) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month")
                    }
                    Text(
                        text = snapshot.month,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onNextMonth) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next month")
                    }
                }

                SyncStatusPill(
                    pendingCount = pendingSyncCount,
                    failedCount = failedSyncCount,
                    onClick = onSyncNow
                )
            }
        }

        // Live Auto-Notification Tracking / Smart Import Banner (flavor-aware)
        item {
            val isAutoBuild = BuildConfig.AUTO_NOTIFICATION_SCANNER_INCLUDED
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = if (isAutoBuild) onOpenSettings else onOpenReview),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (notificationScannerActive && isAutoBuild) {
                        EmeraldPositive.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = if (notificationScannerActive && isAutoBuild) EmeraldPositive else MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !isAutoBuild -> "Smart Import (Share / Paste Bank Alert)"
                                notificationScannerActive -> "Auto Spend Scanner Active"
                                else -> "Enable Auto Spend Detection"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (notificationScannerActive && isAutoBuild) {
                                EmeraldPositive
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                        Text(
                            text = when {
                                !isAutoBuild -> "Share any UPI or bank SMS directly to SpendWise or paste here — parsed 100% locally."
                                notificationScannerActive -> "Monitoring UPI, bank & SMS alerts locally — spends record & sync automatically."
                                else -> "Tap to grant Android Notification Access so daily UPI & bank spends record automatically."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Pending SMS / Notification Auto-Detection Review Banner
        if (pendingDetectionsCount > 0) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenReview),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$pendingDetectionsCount Detected Transaction(s) Ready",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Tap to review, edit, confirm, or reject before adding.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }

        // Executive Wealth Summary Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(DeepIndigo, Color(0xFF0E2048), VandykeBrown)))
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Hello, ${userName.substringBefore(" ").ifBlank { "Member" }}",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Text(
                                text = "Monthly Outflow • ${snapshot.month}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.clickable(onClick = onOpenBudgets)
                        ) {
                            Text(
                                text = if (snapshot.monthlyBudgetPaise > 0) "Budget Active" else "Set Budget",
                                color = RawSiennaLight,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Text(
                        text = FinancialIntelligenceEngine.formatMoney(snapshot.totalExpensePaise, currencyCode),
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )

                    // 3 Key Metric Tiles: Income, Remaining Budget, Today's Spend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroMetricTile(
                            label = "Income",
                            value = FinancialIntelligenceEngine.formatMoney(snapshot.totalIncomePaise, currencyCode),
                            accent = EmeraldPositiveLight,
                            modifier = Modifier.weight(1f)
                        )
                        HeroMetricTile(
                            label = "Remaining",
                            value = if (snapshot.monthlyBudgetPaise > 0) {
                                FinancialIntelligenceEngine.formatMoney(snapshot.remainingBudgetPaise, currencyCode)
                            } else "—",
                            accent = if (snapshot.remainingBudgetPaise < 0) CrimsonDangerLight else RawSiennaLight,
                            modifier = Modifier.weight(1f)
                        )
                        HeroMetricTile(
                            label = "Today",
                            value = FinancialIntelligenceEngine.formatMoney(snapshot.todayExpensePaise, currencyCode),
                            accent = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Budget Utilization Progress Bar
                    if (snapshot.monthlyBudgetPaise > 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Budget Used (${String.format("%.0f", snapshot.budgetUtilizationPercent)}%)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                                Text(
                                    text = "Safe/day: ${FinancialIntelligenceEngine.formatMoney(snapshot.dailySafeAllowancePaise, currencyCode)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RawSiennaLight,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (snapshot.budgetUtilizationPercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                                color = if (snapshot.budgetUtilizationPercent >= 100.0) CrimsonDangerLight else RawSiennaLight,
                                trackColor = Color.White.copy(alpha = 0.16f)
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions Strip (1-tap access to Add Expense, Add Income, Goals & Subscriptions)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionPill(label = "+ Expense", onClick = onOpenAddExpense, modifier = Modifier.weight(1f))
                QuickActionPill(label = "+ Income", onClick = onOpenAddIncome, modifier = Modifier.weight(1f))
                QuickActionPill(label = "Goals", onClick = onOpenGoals, modifier = Modifier.weight(1f))
                QuickActionPill(label = "Bills", onClick = onOpenSubscriptions, modifier = Modifier.weight(1f))
            }
        }

        // Monthly Spending Graph (Daily Bars)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Monthly Spending Trend",
                        style = MaterialTheme.typography.titleMedium
                    )
                    val maxVal = (snapshot.dailySeries.maxOfOrNull { it.spentPaise } ?: 0L).coerceAtLeast(1L)
                    if (snapshot.totalExpensePaise == 0L) {
                        Text(
                            text = "No expenses recorded yet for ${snapshot.month}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                        ) {
                            val count = snapshot.dailySeries.size.coerceAtLeast(1)
                            val spacing = 3.dp.toPx()
                            val barWidth = ((size.width - spacing * (count - 1)) / count).coerceAtLeast(2f)
                            snapshot.dailySeries.forEachIndexed { idx, pt ->
                                val ratio = (pt.spentPaise.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                                val barHeight = (size.height * ratio).coerceAtLeast(if (pt.spentPaise > 0) 6f else 2f)
                                val x = idx * (barWidth + spacing)
                                drawRoundRect(
                                    color = if (pt.spentPaise > 0) RawSienna else Color.Gray.copy(alpha = 0.2f),
                                    topLeft = Offset(x, size.height - barHeight),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Financial Recommendations (Local Offline Engine)
        if (snapshot.recommendations.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Lightbulb, contentDescription = null, tint = RawSienna)
                            Text("Smart Recommendations", style = MaterialTheme.typography.titleMedium)
                        }
                        snapshot.recommendations.forEach { tip ->
                            Text(
                                text = "• $tip",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Recent Transactions Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Transactions", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onOpenTransactions) {
                    Text("See All")
                }
            }
        }

        if (recentTransactions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = "No transactions yet. Record your first expense or income offline anytime.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(recentTransactions.take(6), key = { it.clientId }) { txn ->
                CompactTransactionRow(
                    txn = txn,
                    currencyCode = currencyCode,
                    onClick = { onOpenTransactionDetail(txn.clientId) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(76.dp)) }
    }
}

@Composable
private fun QuickActionPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HeroMetricTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.65f))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SyncStatusPill(pendingCount: Int, failedCount: Int, onClick: () -> Unit) {
    val (icon, label, tint) = when {
        failedCount > 0 -> Triple(Icons.Default.CloudOff, "$failedCount Sync Failed", MaterialTheme.colorScheme.error)
        pendingCount > 0 -> Triple(Icons.Default.CloudSync, "$pendingCount Pending Sync", RawSienna)
        else -> Triple(Icons.Default.CloudDone, "Synced", EmeraldPositive)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.14f),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Default.Sync, contentDescription = "Sync now", tint = tint, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
fun CompactTransactionRow(txn: TransactionEntity, currencyCode: String, onClick: () -> Unit) {
    val isCredit = txn.type == TransactionType.INCOME || txn.type == TransactionType.REFUND
    val amountColor = if (isCredit) EmeraldPositive else MaterialTheme.colorScheme.onSurface
    val prefix = if (isCredit) "+" else "-"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = txn.category.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = txn.description.ifBlank { txn.merchant ?: txn.category },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${txn.category} • ${txn.date} • ${syncStatusLabel(txn.syncStatus)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "$prefix${FinancialIntelligenceEngine.formatMoney(txn.amountPaise, currencyCode)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = amountColor
            )
        }
    }
}

fun syncStatusLabel(status: String): String = when (status) {
    SyncStatus.SYNCED -> "Synced"
    SyncStatus.PENDING_SYNC -> "Waiting sync"
    SyncStatus.FAILED -> "Sync failed"
    else -> "Saved locally"
}
