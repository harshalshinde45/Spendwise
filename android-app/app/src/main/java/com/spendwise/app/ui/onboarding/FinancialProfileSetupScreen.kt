package com.spendwise.app.ui.onboarding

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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.theme.SpendWiseShapes
import com.spendwise.app.ui.theme.SpendWiseSpacing
import kotlin.math.roundToLong

@Composable
fun FinancialProfileSetupScreen(
    initialCurrency: String,
    onSaveProfile: (currency: String, monthlyBudgetPaise: Long, monthlyIncomeTargetPaise: Long) -> Unit,
    onSkip: () -> Unit
) {
    var selectedCurrency by remember { mutableStateOf(initialCurrency) }
    var budgetText by remember { mutableStateOf("") }
    var incomeText by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(SpendWiseSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FINANCIAL PROFILE",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
                TextButton(onClick = onSkip) {
                    Text("Skip for now")
                }
            }

            Text(
                text = "Tailor SpendWise to your monthly rhythm",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Set your preferred currency and optional monthly targets so SpendWise can calculate your daily safe spending allowance right away.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SpendWiseCard {
                Text("Primary Currency", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("INR" to "₹ INR", "USD" to "$ USD", "EUR" to "€ EUR", "GBP" to "£ GBP").forEach { (code, label) ->
                        FilterChip(
                            selected = selectedCurrency == code,
                            onClick = { selectedCurrency = code },
                            label = { Text(label) }
                        )
                    }
                }
            }

            SpendWiseCard {
                Text("Monthly Spending Target (Optional)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { budgetText = it },
                    label = { Text("Monthly Budget ($selectedCurrency)") },
                    placeholder = { Text("e.g., 25000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text("Expected Monthly Income (Optional)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = incomeText,
                    onValueChange = { incomeText = it },
                    label = { Text("Monthly Income ($selectedCurrency)") },
                    placeholder = { Text("e.g., 75000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = {
                    val budgetPaise = ((budgetText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) * 100.0).roundToLong()
                    val incomePaise = ((incomeText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) * 100.0).roundToLong()
                    onSaveProfile(selectedCurrency, budgetPaise, incomePaise)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = SpendWiseShapes.md
            ) {
                Text("Save Profile & Continue")
            }
        }
    }
}
