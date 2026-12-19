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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.local.entity.TransactionType
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.components.SpendWiseSubScreenHeader
import com.spendwise.app.ui.theme.SpendWiseShapes
import com.spendwise.app.ui.theme.SpendWiseSpacing
import java.time.LocalDate
import kotlin.math.roundToLong

@Composable
fun AddTransactionScreen(
    initialType: String = TransactionType.EXPENSE,
    existingTransaction: TransactionEntity? = null,
    currencyCode: String,
    onBack: () -> Unit,
    onSave: (
        existingClientId: String?,
        amountPaise: Long,
        type: String,
        category: String,
        date: String,
        description: String,
        paymentMethod: String
    ) -> Unit
) {
    var selectedType by remember(existingTransaction, initialType) {
        mutableStateOf(existingTransaction?.type ?: initialType)
    }
    var amountText by remember(existingTransaction) {
        mutableStateOf(
            if (existingTransaction != null) String.format("%.2f", existingTransaction.amountPaise / 100.0) else ""
        )
    }
    var description by remember(existingTransaction) {
        mutableStateOf(existingTransaction?.description.orEmpty())
    }
    var selectedCategory by remember(existingTransaction) {
        mutableStateOf(existingTransaction?.category ?: if (initialType == TransactionType.INCOME) "Other" else "Food")
    }
    var dateText by remember(existingTransaction) {
        mutableStateOf(existingTransaction?.date ?: LocalDate.now().toString())
    }
    var paymentMethod by remember(existingTransaction) {
        mutableStateOf(existingTransaction?.paymentMethod ?: "UPI")
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val screenTitle = when {
        existingTransaction != null -> "Edit Transaction"
        selectedType == TransactionType.INCOME -> "Add Income"
        else -> "Add Expense"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpendWiseSpacing.lg)
    ) {
        SpendWiseSubScreenHeader(
            title = screenTitle,
            subtitle = "Saves instantly offline & syncs automatically",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.md)
        ) {
            SpendWiseCard {
                Text("Transaction Type", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        TransactionType.EXPENSE to "Expense",
                        TransactionType.INCOME to "Income",
                        TransactionType.REFUND to "Refund"
                    ).forEach { (typeKey, label) ->
                        FilterChip(
                            selected = selectedType == typeKey,
                            onClick = { selectedType = typeKey },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        validationError = null
                    },
                    label = { Text("Amount ($currencyCode)") },
                    placeholder = { Text("0.00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Merchant / Note") },
                    placeholder = { Text(if (selectedType == TransactionType.INCOME) "e.g., Monthly Salary" else "e.g., Groceries at Blinkit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            SpendWiseCard {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FinancialIntelligenceEngine.DEFAULT_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                Text("Payment Method", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("UPI", "DEBIT_CARD", "CREDIT_CARD", "NET_BANKING", "ATM", "OTHER").forEach { pm ->
                        FilterChip(
                            selected = paymentMethod == pm,
                            onClick = { paymentMethod = pm },
                            label = { Text(pm.replace('_', ' ')) }
                        )
                    }
                }
            }

            if (!validationError.isNullOrBlank()) {
                Text(
                    text = validationError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Button(
                onClick = {
                    val amountVal = amountText.trim().toDoubleOrNull()
                    if (amountVal == null || amountVal <= 0.0) {
                        validationError = "Please enter a valid positive amount."
                        return@Button
                    }
                    if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateText.trim())) {
                        validationError = "Date must be in YYYY-MM-DD format."
                        return@Button
                    }
                    val paise = (amountVal * 100.0).roundToLong()
                    onSave(
                        existingTransaction?.clientId,
                        paise,
                        selectedType,
                        selectedCategory,
                        dateText.trim(),
                        description.trim().ifBlank { selectedCategory },
                        paymentMethod
                    )
                    onBack()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = SpendWiseShapes.md
            ) {
                Text(if (existingTransaction != null) "Save Changes" else "Save Transaction")
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}
