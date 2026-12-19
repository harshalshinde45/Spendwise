package com.spendwise.app.ui.review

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.local.entity.PendingDetectionEntity
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import kotlin.math.roundToLong

@Composable
fun PendingReviewScreen(
    detections: List<PendingDetectionEntity>,
    currencyCode: String,
    parseFeedback: String?,
    onBack: () -> Unit,
    onParsePastedText: (String) -> Unit,
    onClearFeedback: () -> Unit,
    onConfirm: (PendingDetectionEntity, Long, String, String, String, String) -> Unit,
    onReject: (String) -> Unit
) {
    var editing by remember { mutableStateOf<PendingDetectionEntity?>(null) }
    var pasteInput by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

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
            Column {
                Text("Smart Import & Review", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Share or paste bank/UPI SMS alerts to parse locally",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Play-Protect-Safe On-Device Smart Paste / Share Parser Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Smart Paste Bank / UPI Alert", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Paste any bank debit, UPI payment, or refund message — or share it directly from Messages to SpendWise. Parsed 100% locally on-device with zero SMS permissions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = pasteInput,
                            onValueChange = {
                                pasteInput = it
                                if (parseFeedback != null) onClearFeedback()
                            },
                            placeholder = { Text("e.g., INR 450.00 debited to Swiggy via UPI Ref 43219087...") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val clipText = clipboard.getText()?.text.orEmpty()
                                    if (clipText.isNotBlank()) {
                                        pasteInput = clipText
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null)
                                Text(" Paste")
                            }
                            Button(
                                onClick = {
                                    if (pasteInput.isNotBlank()) {
                                        onParsePastedText(pasteInput)
                                        pasteInput = ""
                                    }
                                },
                                enabled = pasteInput.isNotBlank(),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Parse Locally")
                            }
                        }

                        if (!parseFeedback.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = parseFeedback,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (detections.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = "No pending transactions awaiting review. Paste or share a bank/UPI message above to extract it immediately.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(detections, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.merchant, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    FinancialIntelligenceEngine.formatMoney(item.amountPaise, currencyCode),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "${item.type.uppercase()} • ${item.category} • ${item.paymentMethod} • ${item.date}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Extracted via ${item.detectionSource.uppercase()} (${item.bank ?: item.rawSender}) • ${(item.confidenceScore * 100).toInt()}% confidence" +
                                    (item.transactionReference?.let { " • Ref: $it" } ?: ""),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (item.possibleDuplicate) {
                                Surface(
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                        Text(
                                            "Possible duplicate of an existing transaction",
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onConfirm(item, item.amountPaise, item.category, item.merchant, item.type, item.date)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                    Text("Confirm")
                                }
                                OutlinedButton(
                                    onClick = { editing = item },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit")
                                }
                                OutlinedButton(
                                    onClick = { onReject(item.id) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Reject", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(60.dp)) }
        }
    }

    if (editing != null) {
        val target = editing!!
        var merchantText by remember { mutableStateOf(target.merchant) }
        var amountText by remember { mutableStateOf(String.format("%.2f", target.amountPaise / 100.0)) }
        var categoryText by remember { mutableStateOf(target.category) }
        var dateText by remember { mutableStateOf(target.date) }

        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit Extracted Transaction") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = merchantText, onValueChange = { merchantText = it }, label = { Text("Merchant") })
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Amount (₹)") })
                    OutlinedTextField(value = categoryText, onValueChange = { categoryText = it }, label = { Text("Category") })
                    OutlinedTextField(value = dateText, onValueChange = { dateText = it }, label = { Text("Date (YYYY-MM-DD)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val paise = ((amountText.toDoubleOrNull() ?: (target.amountPaise / 100.0)) * 100.0).roundToLong()
                    onConfirm(target, paise, categoryText.ifBlank { "Other" }, merchantText.ifBlank { target.merchant }, target.type, dateText)
                    editing = null
                }) { Text("Confirm & Save") }
            },
            dismissButton = {
                TextButton(onClick = { editing = null }) { Text("Cancel") }
            }
        )
    }
}
