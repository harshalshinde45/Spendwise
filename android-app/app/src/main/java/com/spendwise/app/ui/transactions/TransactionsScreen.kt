package com.spendwise.app.ui.transactions

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.local.entity.TransactionType
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.ui.dashboard.syncStatusLabel
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.RawSienna
import java.time.LocalDate
import kotlin.math.roundToLong

@Composable
fun TransactionsScreen(
    transactions: List<TransactionEntity>,
    selectedMonth: String,
    currencyCode: String,
    onOpenTransactionDetail: (String) -> Unit,
    onSaveTransaction: (
        existingClientId: String?,
        amountPaise: Long,
        type: String,
        category: String,
        date: String,
        description: String,
        paymentMethod: String
    ) -> Unit,
    onDeleteTransaction: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedDateFilter by remember { mutableStateOf("Month") } // All | Month | Today | Week
    var editingTarget by remember { mutableStateOf<TransactionEntity?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var deletingTarget by remember { mutableStateOf<TransactionEntity?>(null) }

    val today = LocalDate.now()
    val filtered = remember(transactions, searchQuery, selectedCategory, selectedDateFilter, selectedMonth) {
        transactions.filter { txn ->
            val matchesQuery = searchQuery.isBlank() ||
                txn.description.contains(searchQuery, ignoreCase = true) ||
                txn.category.contains(searchQuery, ignoreCase = true) ||
                (txn.merchant?.contains(searchQuery, ignoreCase = true) == true)

            val matchesCat = selectedCategory == "All" || txn.category.equals(selectedCategory, ignoreCase = true)

            val matchesDate = when (selectedDateFilter) {
                "Today" -> txn.date == today.toString()
                "Week" -> runCatching { !LocalDate.parse(txn.date).isBefore(today.minusDays(6)) }.getOrDefault(false)
                "Month" -> txn.date.startsWith(selectedMonth)
                else -> true
            }
            matchesQuery && matchesCat && matchesDate
        }
    }

    // Single FAB for adding expenses or income — prevents duplicate Add buttons
    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingTarget = null
                    showEditorDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Transaction")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Transactions", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search merchant, note, or category...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Date Filter Row
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Month", "Today", "Week", "All").forEach { option ->
                    FilterChip(
                        selected = selectedDateFilter == option,
                        onClick = { selectedDateFilter = option },
                        label = { Text(option) }
                    )
                }
            }

            // Category Filter Row
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (listOf("All") + FinancialIntelligenceEngine.DEFAULT_CATEGORIES).forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }

            if (filtered.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = "No matching transactions found. Tap + to record an expense or income offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filtered, key = { it.clientId }) { txn ->
                        val isCredit = txn.type == TransactionType.INCOME || txn.type == TransactionType.REFUND
                        Card(
                            onClick = { onOpenTransactionDetail(txn.clientId) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = txn.description.ifBlank { txn.merchant ?: txn.category },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${txn.category} • ${txn.paymentMethod} • ${txn.date}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${txn.source.uppercase()} • ${syncStatusLabel(txn.syncStatus)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RawSienna
                                    )
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = (if (isCredit) "+" else "-") +
                                            FinancialIntelligenceEngine.formatMoney(txn.amountPaise, currencyCode),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCredit) EmeraldPositive else MaterialTheme.colorScheme.onSurface
                                    )
                                    Row {
                                        IconButton(onClick = {
                                            editingTarget = txn
                                            showEditorDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit")
                                        }
                                        IconButton(onClick = { deletingTarget = txn }) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }

    if (showEditorDialog) {
        TransactionEditorDialog(
            existing = editingTarget,
            onDismiss = { showEditorDialog = false },
            onSave = { amountPaise, type, category, date, description, method ->
                onSaveTransaction(
                    editingTarget?.clientId,
                    amountPaise,
                    type,
                    category,
                    date,
                    description,
                    method
                )
                showEditorDialog = false
            }
        )
    }

    if (deletingTarget != null) {
        val target = deletingTarget!!
        AlertDialog(
            onDismissRequest = { deletingTarget = null },
            title = { Text("Delete Transaction?") },
            text = { Text("Remove \"${target.description.ifBlank { target.category }}\"? Deletion syncs automatically when online.") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteTransaction(target.clientId)
                    deletingTarget = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TransactionEditorDialog(
    existing: TransactionEntity?,
    onDismiss: () -> Unit,
    onSave: (Long, String, String, String, String, String) -> Unit
) {
    var type by remember { mutableStateOf(existing?.type ?: TransactionType.EXPENSE) }
    var amountText by remember {
        mutableStateOf(if (existing != null) String.format("%.2f", existing.amountPaise / 100.0) else "")
    }
    var category by remember { mutableStateOf(existing?.category ?: "Food") }
    var date by remember { mutableStateOf(existing?.date ?: LocalDate.now().toString()) }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var paymentMethod by remember { mutableStateOf(existing?.paymentMethod ?: "UPI") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Transaction" else "Edit Transaction") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val types = listOf(TransactionType.EXPENSE to "Expense", TransactionType.INCOME to "Income")
                    types.forEachIndexed { idx, (code, label) ->
                        SegmentedButton(
                            selected = type == code,
                            onClick = { type = code },
                            shape = SegmentedButtonDefaults.itemShape(idx, types.size)
                        ) { Text(label) }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description / Merchant") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Category", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FinancialIntelligenceEngine.DEFAULT_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                Text("Payment Method", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("UPI", "DEBIT_CARD", "CREDIT_CARD", "NET_BANKING", "ATM", "OTHER").forEach { m ->
                        FilterChip(
                            selected = paymentMethod == m,
                            onClick = { paymentMethod = m },
                            label = { Text(m.replace("_", " ")) }
                        )
                    }
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = amountText.trim().toDoubleOrNull()
                val validDate = runCatching { LocalDate.parse(date.trim()) }.isSuccess
                if (parsed == null || parsed <= 0.0) {
                    errorMsg = "Enter a valid positive amount."
                } else if (!validDate) {
                    errorMsg = "Date must be YYYY-MM-DD."
                } else {
                    onSave((parsed * 100.0).roundToLong(), type, category, date.trim(), description.trim(), paymentMethod)
                }
            }) {
                Text("Save Offline")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
