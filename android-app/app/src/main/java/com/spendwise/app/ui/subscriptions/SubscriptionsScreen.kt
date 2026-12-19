package com.spendwise.app.ui.subscriptions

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.local.entity.SubscriptionEntity
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.components.SpendWiseEmptyState
import com.spendwise.app.ui.components.SpendWiseStatusChip
import com.spendwise.app.ui.components.SpendWiseSubScreenHeader
import com.spendwise.app.ui.theme.AmberWarning
import com.spendwise.app.ui.theme.CrimsonDanger
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.SpendWiseSpacing
import java.time.LocalDate
import kotlin.math.roundToLong

@Composable
fun SubscriptionsScreen(
    subscriptions: List<SubscriptionEntity>,
    detectedRecurringMerchants: List<Pair<String, Long>>,
    currencyCode: String,
    onBack: () -> Unit,
    onSaveSubscription: (name: String, amountPaise: Long, cycle: String, nextDueDate: String, category: String) -> Unit,
    onDeleteSubscription: (clientId: String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }

    val monthlyBurnPaise = subscriptions.filter { it.isActive }.sumOf { sub ->
        when (sub.billingCycle) {
            "YEARLY" -> sub.amountPaise / 12L
            "WEEKLY" -> sub.amountPaise * 4L
            else -> sub.amountPaise
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpendWiseSpacing.lg)
    ) {
        SpendWiseSubScreenHeader(
            title = "Subscriptions & Bills",
            subtitle = "Track recurring outflows & renewal dates",
            onBack = onBack,
            trailing = {
                IconButton(onClick = { showAddDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add subscription")
                }
            }
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.md)) {
            item {
                SpendWiseCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    Text("ESTIMATED MONTHLY RECURRING COMMITMENT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = FinancialIntelligenceEngine.formatMoney(monthlyBurnPaise, currencyCode),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Annualized: ${FinancialIntelligenceEngine.formatMoney(monthlyBurnPaise * 12L, currencyCode)} • ${subscriptions.count { it.isActive }} active plan(s)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }

            if (detectedRecurringMerchants.isNotEmpty()) {
                item {
                    SpendWiseCard {
                        Text("Detected Recurring Patterns", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Repeated similar payments found in your ledger — tap to track as a subscription:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        detectedRecurringMerchants.take(4).forEach { (merchant, avgPaise) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(merchant, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "~${FinancialIntelligenceEngine.formatMoney(avgPaise, currencyCode)} / month",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(onClick = {
                                    onSaveSubscription(
                                        merchant,
                                        avgPaise,
                                        "MONTHLY",
                                        LocalDate.now().plusMonths(1).toString(),
                                        "Entertainment"
                                    )
                                }) { Text("Track") }
                            }
                        }
                    }
                }
            }

            if (subscriptions.isEmpty()) {
                item {
                    SpendWiseEmptyState(
                        icon = Icons.Default.Autorenew,
                        title = "No Subscriptions Tracked",
                        message = "Add streaming, broadband, cloud, or gym plans so SpendWise can forecast recurring charges and alert you before renewals.",
                        actionLabel = "Add Subscription",
                        onAction = { showAddDialog = true }
                    )
                }
            } else {
                items(subscriptions, key = { it.clientId }) { sub ->
                    SpendWiseCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sub.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${sub.billingCycle} • Next due: ${sub.nextDueDate} • ${sub.category}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = FinancialIntelligenceEngine.formatMoney(sub.amountPaise, currencyCode),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                SpendWiseStatusChip(
                                    label = if (sub.isActive) "Active" else "Paused",
                                    tint = if (sub.isActive) EmeraldPositive else AmberWarning
                                )
                            }
                            IconButton(onClick = { onDeleteSubscription(sub.clientId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete subscription", tint = CrimsonDanger)
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(60.dp)) }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var cycle by remember { mutableStateOf("MONTHLY") }
        var dueDate by remember { mutableStateOf(LocalDate.now().plusMonths(1).toString()) }
        var category by remember { mutableStateOf("Entertainment") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Subscription") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Service Name") }, placeholder = { Text("e.g., Netflix, JioFiber") }, singleLine = true)
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount ($currencyCode)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WEEKLY", "MONTHLY", "YEARLY").forEach { c ->
                            FilterChip(selected = cycle == c, onClick = { cycle = c }, label = { Text(c.lowercase().replaceFirstChar { it.uppercase() }) })
                        }
                    }
                    OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Next Due Date (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val paise = ((amount.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    if (name.isNotBlank() && paise > 0L && Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dueDate.trim())) {
                        onSaveSubscription(name.trim(), paise, cycle, dueDate.trim(), category.ifBlank { "Entertainment" })
                        showAddDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
