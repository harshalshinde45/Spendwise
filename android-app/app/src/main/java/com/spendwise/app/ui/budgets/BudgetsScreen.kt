package com.spendwise.app.ui.budgets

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.domain.intelligence.FinancialSnapshot
import com.spendwise.app.ui.theme.CrimsonDanger
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.RawSienna
import kotlin.math.roundToLong

@Composable
fun BudgetsScreen(
    snapshot: FinancialSnapshot,
    currencyCode: String,
    alertThresholds: List<Int>,
    onSaveBudget: (monthlyLimitPaise: Long, categoryLimits: Map<String, Long>) -> Unit,
    onUpdateThresholds: (List<Int>) -> Unit
) {
    var monthlyInput by remember(snapshot.month, snapshot.monthlyBudgetPaise) {
        mutableStateOf(
            if (snapshot.monthlyBudgetPaise > 0) (snapshot.monthlyBudgetPaise / 100L).toString() else ""
        )
    }

    val categoryInputs = remember(snapshot.month, snapshot.categoryBreakdown) {
        mutableStateMapOf<String, String>().apply {
            FinancialIntelligenceEngine.DEFAULT_CATEGORIES.forEach { cat ->
                val existing = snapshot.categoryBreakdown.firstOrNull { it.category == cat }?.limitPaise ?: 0L
                put(cat, if (existing > 0) (existing / 100L).toString() else "")
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text("Budgets • ${snapshot.month}", style = MaterialTheme.typography.headlineMedium)
        }

        // Monthly Budget Overview & Daily Safe Allowance Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Monthly Spending Limit", style = MaterialTheme.typography.titleMedium)

                    if (snapshot.monthlyBudgetPaise > 0) {
                        val util = snapshot.budgetUtilizationPercent
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "Spent: ${FinancialIntelligenceEngine.formatMoney(snapshot.totalExpensePaise, currencyCode)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Remaining: ${FinancialIntelligenceEngine.formatMoney(snapshot.remainingBudgetPaise, currencyCode)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (snapshot.remainingBudgetPaise < 0) CrimsonDanger else EmeraldPositive
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (util / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = if (util >= 90.0) CrimsonDanger else RawSienna
                        )
                        Text(
                            text = "Daily Safe Spending Allowance: ${FinancialIntelligenceEngine.formatMoney(snapshot.dailySafeAllowancePaise, currencyCode)}/day (${snapshot.daysRemaining} days remaining)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    OutlinedTextField(
                        value = monthlyInput,
                        onValueChange = { monthlyInput = it },
                        label = { Text("Monthly Budget Limit (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            val monthlyPaise = ((monthlyInput.trim().toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                            val catMap = mutableMapOf<String, Long>()
                            for ((cat, rawVal) in categoryInputs) {
                                val p = ((rawVal.trim().toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                                if (p > 0) catMap[cat] = p
                            }
                            onSaveBudget(monthlyPaise, catMap)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save Budgets Offline")
                    }
                }
            }
        }

        // Configurable Budget Alert Thresholds (50%, 75%, 90%, 100%)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Budget Alert Thresholds", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Choose when local budget notifications fire automatically.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(50, 75, 90, 100).forEach { threshold ->
                            val active = threshold in alertThresholds
                            FilterChip(
                                selected = active,
                                onClick = {
                                    val next = if (active) alertThresholds - threshold else alertThresholds + threshold
                                    if (next.isNotEmpty()) onUpdateThresholds(next)
                                },
                                label = { Text("$threshold%") }
                            )
                        }
                    }
                }
            }
        }

        // Category-Specific Budgets
        item {
            Text("Category-Specific Budgets", style = MaterialTheme.typography.titleMedium)
        }

        items(FinancialIntelligenceEngine.DEFAULT_CATEGORIES) { cat ->
            val breakdown = snapshot.categoryBreakdown.firstOrNull { it.category == cat }
            val spent = breakdown?.spentPaise ?: 0L
            val limit = breakdown?.limitPaise ?: 0L
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(cat, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Spent: ${FinancialIntelligenceEngine.formatMoney(spent, currencyCode)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (limit > 0 && spent > limit) CrimsonDanger else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (limit > 0) {
                        LinearProgressIndicator(
                            progress = { (spent.toFloat() / limit.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = if (spent > limit) CrimsonDanger else RawSienna
                        )
                    }
                    OutlinedTextField(
                        value = categoryInputs[cat] ?: "",
                        onValueChange = { categoryInputs[cat] = it },
                        label = { Text("$cat Cap (₹, optional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(76.dp)) }
    }
}
