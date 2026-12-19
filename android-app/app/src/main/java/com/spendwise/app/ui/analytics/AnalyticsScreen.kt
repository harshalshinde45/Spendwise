package com.spendwise.app.ui.analytics

import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.domain.intelligence.FinancialSnapshot
import com.spendwise.app.ui.theme.CrimsonDanger
import com.spendwise.app.ui.theme.EmeraldPositive
import com.spendwise.app.ui.theme.RawSienna
import java.time.YearMonth

@Composable
fun AnalyticsScreen(
    snapshot: FinancialSnapshot,
    allTransactions: List<TransactionEntity>,
    currencyCode: String
) {
    var granularity by remember { mutableStateOf("Daily") } // Daily | Weekly | Monthly

    // 6-month trend derived purely locally from Room
    val monthlySeries = remember(allTransactions, snapshot.month) {
        val currentYm = runCatching { YearMonth.parse(snapshot.month) }.getOrDefault(YearMonth.now())
        (5 downTo 0).map { offset ->
            val ym = currentYm.minusMonths(offset.toLong())
            val key = ym.toString()
            val total = allTransactions
                .filter { FinancialIntelligenceEngine.isOutgoingExpense(it) && it.date.startsWith(key) }
                .sumOf { it.amountPaise }
            ym.month.name.take(3) to total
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
            Text("Analytics • ${snapshot.month}", style = MaterialTheme.typography.headlineMedium)
        }

        // Income vs. Expenses Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Income vs. Expenses", style = MaterialTheme.typography.titleMedium)
                    val maxBar = maxOf(snapshot.totalIncomePaise, snapshot.totalExpensePaise, 1L)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Income", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            FinancialIntelligenceEngine.formatMoney(snapshot.totalIncomePaise, currencyCode),
                            fontWeight = FontWeight.Bold,
                            color = EmeraldPositive
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (snapshot.totalIncomePaise.toFloat() / maxBar.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = EmeraldPositive
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Expenses", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            FinancialIntelligenceEngine.formatMoney(snapshot.totalExpensePaise, currencyCode),
                            fontWeight = FontWeight.Bold,
                            color = RawSienna
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (snapshot.totalExpensePaise.toFloat() / maxBar.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = RawSienna
                    )

                    Text(
                        text = "Net Savings: ${FinancialIntelligenceEngine.formatMoney(snapshot.netSavingsPaise, currencyCode)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (snapshot.netSavingsPaise >= 0) EmeraldPositive else CrimsonDanger
                    )
                }
            }
        }

        // Spending Chart (Daily / Weekly / Monthly)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Spending Trends", style = MaterialTheme.typography.titleMedium)

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val modes = listOf("Daily", "Weekly", "Monthly")
                        modes.forEachIndexed { idx, label ->
                            SegmentedButton(
                                selected = granularity == label,
                                onClick = { granularity = label },
                                shape = SegmentedButtonDefaults.itemShape(idx, modes.size)
                            ) { Text(label) }
                        }
                    }

                    val chartValues: List<Pair<String, Long>> = when (granularity) {
                        "Weekly" -> snapshot.weeklySeries.map { it.weekLabel to it.spentPaise }
                        "Monthly" -> monthlySeries
                        else -> snapshot.dailySeries.map { it.dayOfMonth.toString() to it.spentPaise }
                    }
                    val maxVal = (chartValues.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        val count = chartValues.size.coerceAtLeast(1)
                        val gap = if (granularity == "Daily") 3.dp.toPx() else 12.dp.toPx()
                        val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(3f)
                        chartValues.forEachIndexed { idx, (_, value) ->
                            val h = (size.height * (value.toFloat() / maxVal.toFloat()))
                                .coerceAtLeast(if (value > 0) 6f else 2f)
                            val x = idx * (barW + gap)
                            drawRoundRect(
                                color = if (value > 0) RawSienna else Color.Gray.copy(alpha = 0.2f),
                                topLeft = Offset(x, size.height - h),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                        }
                    }

                    if (granularity != "Daily") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            chartValues.forEach { (lbl, _) ->
                                Text(lbl, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Text(
                        text = "Avg Daily Spend: ${FinancialIntelligenceEngine.formatMoney(snapshot.avgDailySpendPaise, currencyCode)} • Projected Month-End: ${FinancialIntelligenceEngine.formatMoney(snapshot.projectedMonthEndPaise, currencyCode)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Category-Wise Breakdown
        item {
            Text("Category-Wise Analysis", style = MaterialTheme.typography.titleMedium)
        }

        val activeCats = snapshot.categoryBreakdown.filter { it.spentPaise > 0 }
        if (activeCats.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = "Record expenses to view category breakdown and spending percentages.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(activeCats) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${item.category} (${item.count})", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${FinancialIntelligenceEngine.formatMoney(item.spentPaise, currencyCode)} (${String.format("%.1f", item.sharePercent)}%)",
                                fontWeight = FontWeight.Bold,
                                color = RawSienna
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (item.sharePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = RawSienna
                        )
                    }
                }
            }
        }

        // Merchant-Level Analysis
        if (snapshot.topMerchants.isNotEmpty()) {
            item {
                Text("Top Merchants", style = MaterialTheme.typography.titleMedium)
            }
            items(snapshot.topMerchants) { m ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.merchant, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${m.count} txn(s) • Avg ${FinancialIntelligenceEngine.formatMoney(m.avgTicketPaise, currencyCode)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = FinancialIntelligenceEngine.formatMoney(m.spentPaise, currencyCode),
                            fontWeight = FontWeight.Bold,
                            color = RawSienna
                        )
                    }
                }
            }
        }

        // Constructive Behavioral Intelligence
        if (snapshot.behavioralPatterns.isNotEmpty()) {
            item {
                Text("Spending Patterns", style = MaterialTheme.typography.titleMedium)
            }
            items(snapshot.behavioralPatterns) { pat ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(pat.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(pat.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f))
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(76.dp)) }
    }
}
