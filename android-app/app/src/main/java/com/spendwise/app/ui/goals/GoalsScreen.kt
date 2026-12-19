package com.spendwise.app.ui.goals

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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import com.spendwise.app.data.local.entity.GoalEntity
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.ui.components.SpendWiseCard
import com.spendwise.app.ui.components.SpendWiseEmptyState
import com.spendwise.app.ui.components.SpendWiseSubScreenHeader
import com.spendwise.app.ui.components.SpendWiseUtilizationBar
import com.spendwise.app.ui.theme.CrimsonDanger
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.SpendWiseShapes
import com.spendwise.app.ui.theme.SpendWiseSpacing
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

@Composable
fun GoalsScreen(
    goals: List<GoalEntity>,
    currencyCode: String,
    monthlyNetSavingsPaise: Long,
    onBack: () -> Unit,
    onCreateGoal: (name: String, targetPaise: Long, savedPaise: Long, targetDate: String) -> Unit,
    onContribute: (clientId: String, amountPaise: Long) -> Unit,
    onDeleteGoal: (clientId: String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var contributingGoal by remember { mutableStateOf<GoalEntity?>(null) }

    val totalTargetPaise = goals.sumOf { it.targetPaise }
    val totalSavedPaise = goals.sumOf { it.savedPaise }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = SpendWiseSpacing.lg)
    ) {
        SpendWiseSubScreenHeader(
            title = "Savings Goals",
            subtitle = "Offline-first targets with savings forecasting",
            onBack = onBack,
            trailing = {
                IconButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add savings goal")
                }
            }
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(SpendWiseSpacing.md)) {
            if (goals.isNotEmpty()) {
                item {
                    SpendWiseCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                        Text("TOTAL SAVED ACROSS ${goals.size} GOAL(S)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "${FinancialIntelligenceEngine.formatMoney(totalSavedPaise, currencyCode)} / ${FinancialIntelligenceEngine.formatMoney(totalTargetPaise, currencyCode)}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        val overallPct = if (totalTargetPaise > 0) (totalSavedPaise.toDouble() / totalTargetPaise) * 100.0 else 0.0
                        SpendWiseUtilizationBar(percent = overallPct)
                    }
                }
            }

            if (goals.isEmpty()) {
                item {
                    SpendWiseEmptyState(
                        icon = Icons.Default.Savings,
                        title = "No Savings Goals Yet",
                        message = "Create an emergency fund, travel, or investment goal to track progress and monthly saving targets offline.",
                        actionLabel = "Create First Goal",
                        onAction = { showCreateDialog = true }
                    )
                }
            } else {
                items(goals, key = { it.clientId }) { goal ->
                    val progressPct = if (goal.targetPaise > 0) {
                        (goal.savedPaise.toDouble() / goal.targetPaise.toDouble()) * 100.0
                    } else 0.0
                    val remainingPaise = (goal.targetPaise - goal.savedPaise).coerceAtLeast(0L)
                    val forecastNote = buildGoalForecast(remainingPaise, goal.targetDate, monthlyNetSavingsPaise, currencyCode)

                    SpendWiseCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(goal.name, style = MaterialTheme.typography.titleMedium)
                                if (goal.targetDate.isNotBlank()) {
                                    Text(
                                        text = "Target date: ${goal.targetDate}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteGoal(goal.clientId) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete goal", tint = CrimsonDanger)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = FinancialIntelligenceEngine.formatMoney(goal.savedPaise, currencyCode),
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldPositive,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "of ${FinancialIntelligenceEngine.formatMoney(goal.targetPaise, currencyCode)} (${String.format("%.0f", progressPct.coerceAtMost(100.0))}%)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        SpendWiseUtilizationBar(percent = progressPct)

                        Text(
                            text = forecastNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onContribute(goal.clientId, 50_000L) },
                                shape = SpendWiseShapes.sm
                            ) { Text("+₹500") }
                            Button(
                                onClick = { contributingGoal = goal },
                                modifier = Modifier.weight(1f),
                                shape = SpendWiseShapes.sm
                            ) { Text("Add Contribution") }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(60.dp)) }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        var saved by remember { mutableStateOf("0") }
        var targetDate by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Savings Goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal Name") }, placeholder = { Text("e.g., Emergency Fund") }, singleLine = true)
                    OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Target Amount ($currencyCode)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = saved, onValueChange = { saved = it }, label = { Text("Already Saved ($currencyCode)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = targetDate, onValueChange = { targetDate = it }, label = { Text("Target Date (YYYY-MM-DD, optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val targetPaise = ((target.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    val savedPaise = ((saved.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) * 100.0).roundToLong()
                    if (name.isNotBlank() && targetPaise >= 100L) {
                        onCreateGoal(name.trim(), targetPaise, savedPaise, targetDate.trim())
                        showCreateDialog = false
                    }
                }) { Text("Save Goal") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }

    if (contributingGoal != null) {
        val g = contributingGoal!!
        var amountStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { contributingGoal = null },
            title = { Text("Contribute to ${g.name}") },
            text = {
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Contribution ($currencyCode)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val paise = ((amountStr.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    if (paise > 0L) {
                        onContribute(g.clientId, paise)
                        contributingGoal = null
                    }
                }) { Text("Add Savings") }
            },
            dismissButton = { TextButton(onClick = { contributingGoal = null }) { Text("Cancel") } }
        )
    }
}

private fun buildGoalForecast(
    remainingPaise: Long,
    targetDate: String,
    monthlyNetSavingsPaise: Long,
    currencyCode: String
): String {
    if (remainingPaise <= 0L) return "Goal reached! Great financial discipline."
    if (targetDate.isNotBlank()) {
        val target = runCatching { LocalDate.parse(targetDate) }.getOrNull()
        if (target != null && target.isAfter(LocalDate.now())) {
            val months = ChronoUnit.MONTHS.between(LocalDate.now(), target).coerceAtLeast(1L)
            val neededPerMonth = remainingPaise / months
            return "Save ~${FinancialIntelligenceEngine.formatMoney(neededPerMonth, currencyCode)}/month to hit your target date."
        }
    }
    if (monthlyNetSavingsPaise > 0L) {
        val estMonths = ((remainingPaise + monthlyNetSavingsPaise - 1L) / monthlyNetSavingsPaise).coerceAtLeast(1L)
        return "At this month's net savings rate, estimated completion in ~$estMonths month(s)."
    }
    return "${FinancialIntelligenceEngine.formatMoney(remainingPaise, currencyCode)} remaining to reach target."
}
