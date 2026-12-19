package com.spendwise.app.ui.transactions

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.local.entity.SyncStatus
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.local.entity.TransactionType
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.components.SpendWiseStatusChip
import com.spendwise.app.ui.components.SpendWiseSubScreenHeader
import com.spendwise.app.ui.theme.AmberWarning
import com.spendwise.app.ui.theme.CrimsonDanger
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.SpendWiseShapes
import com.spendwise.app.ui.theme.SpendWiseSpacing

@Composable
fun TransactionDetailScreen(
    transaction: TransactionEntity?,
    currencyCode: String,
    onBack: () -> Unit,
    onEdit: (TransactionEntity) -> Unit,
    onDelete: (String) -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpendWiseSpacing.lg)
    ) {
        SpendWiseSubScreenHeader(
            title = "Transaction Details",
            subtitle = "Encrypted offline-first record",
            onBack = onBack
        )

        if (transaction == null) {
            SpendWiseCard {
                Text("Transaction not found or already deleted.", style = MaterialTheme.typography.bodyMedium)
            }
            return
        }

        val isCredit = transaction.type == TransactionType.INCOME || transaction.type == TransactionType.REFUND
        val prefix = if (isCredit) "+" else "-"
        val amountColor = if (isCredit) EmeraldPositive else MaterialTheme.colorScheme.onSurface
        val (syncLabel, syncColor, syncIcon) = when (transaction.syncStatus) {
            SyncStatus.SYNCED -> Triple("Synced to Cloud", EmeraldPositive, Icons.Default.CloudDone)
            SyncStatus.FAILED -> Triple("Sync Failed — Will Retry", CrimsonDanger, Icons.Default.CloudOff)
            else -> Triple("Saved Locally • Waiting Sync", AmberWarning, Icons.Default.CloudSync)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.md)
        ) {
            SpendWiseCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = transaction.type.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    SpendWiseStatusChip(label = syncLabel, tint = syncColor, icon = syncIcon)
                }
                Text(
                    text = "$prefix${FinancialIntelligenceEngine.formatMoney(transaction.amountPaise, currencyCode)}",
                    style = MaterialTheme.typography.displaySmall,
                    color = amountColor
                )
                Text(
                    text = transaction.description.ifBlank { transaction.merchant ?: transaction.category },
                    style = MaterialTheme.typography.titleMedium
                )
            }

            SpendWiseCard {
                DetailRow("Category", transaction.category)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                DetailRow("Date", transaction.date)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                DetailRow("Payment Method", transaction.paymentMethod)
                if (!transaction.merchant.isNullOrBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    DetailRow("Merchant", transaction.merchant)
                }
                if (!transaction.bank.isNullOrBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    DetailRow("Bank / Provider", transaction.bank)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                DetailRow("Source", if (transaction.source == "sms") "Auto-Detected" else "Manual Entry")
                if (!transaction.transactionReference.isNullOrBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    DetailRow("Reference / UTR", transaction.transactionReference)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                DetailRow("Idempotency ID", transaction.clientId.take(14) + "…")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpendWiseSpacing.md)
            ) {
                Button(
                    onClick = { onEdit(transaction) },
                    modifier = Modifier.weight(1f),
                    shape = SpendWiseShapes.md
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Text("  Edit")
                }
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.weight(1f),
                    shape = SpendWiseShapes.md,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonDanger)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Text("  Delete")
                }
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }

    if (showDeleteConfirm && transaction != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Transaction?") },
            text = { Text("This record will be removed from your local ledger and synchronized deletion will be sent to the cloud.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(transaction.clientId)
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonDanger)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
