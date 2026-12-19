package com.spendwise.app.domain.intelligence

import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.local.entity.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

data class CategoryBreakdownItem(
    val category: String,
    val spentPaise: Long,
    val count: Int,
    val sharePercent: Double,
    val limitPaise: Long = 0L,
    val limitUtilizationPercent: Double = 0.0,
    val isOverLimit: Boolean = false
)

data class DailyPoint(
    val dayOfMonth: Int,
    val date: String,
    val spentPaise: Long
)

data class WeeklyPoint(
    val weekLabel: String,
    val spentPaise: Long
)

data class BudgetAlertEvent(
    val thresholdPercent: Int,
    val title: String,
    val message: String,
    val isCritical: Boolean
)

data class MerchantSummary(
    val merchant: String,
    val spentPaise: Long,
    val count: Int,
    val avgTicketPaise: Long
)

data class BehavioralPattern(
    val title: String,
    val detail: String
)

data class AffordabilityResult(
    val requestedPaise: Long,
    val canAffordWithinBudget: Boolean?,
    val remainingAfterPaise: Long,
    val newDailySafeAllowancePaise: Long,
    val summary: String
)

data class FinancialSnapshot(
    val month: String,
    val totalIncomePaise: Long,
    val totalExpensePaise: Long,
    val totalRefundPaise: Long,
    val netSavingsPaise: Long,
    val todayExpensePaise: Long,
    val monthlyBudgetPaise: Long,
    val remainingBudgetPaise: Long,
    val budgetUtilizationPercent: Double,
    val daysElapsed: Int,
    val daysRemaining: Int,
    val totalDaysInMonth: Int,
    val dailySafeAllowancePaise: Long,
    val avgDailySpendPaise: Long,
    val projectedMonthEndPaise: Long,
    val estimatedExhaustionDay: Int?,
    val categoryBreakdown: List<CategoryBreakdownItem>,
    val topMerchants: List<MerchantSummary>,
    val behavioralPatterns: List<BehavioralPattern>,
    val dailySeries: List<DailyPoint>,
    val weeklySeries: List<WeeklyPoint>,
    val unusualExpenses: List<TransactionEntity>,
    val recommendations: List<String>,
    val triggeredAlerts: List<BudgetAlertEvent>
)

/**
 * Pure deterministic local Financial Intelligence Engine.
 * Works 100% offline using integer minor-unit (paise) calculations—never relies on AI for math.
 */
object FinancialIntelligenceEngine {

    val DEFAULT_CATEGORIES = listOf(
        "Food",
        "Transport",
        "Rent & Bills",
        "Shopping",
        "Entertainment",
        "Health",
        "Education",
        "Personal Care",
        "Other"
    )

    fun isOutgoingExpense(txn: TransactionEntity): Boolean {
        return !txn.isDeleted &&
            txn.type != TransactionType.INCOME &&
            txn.type != TransactionType.REFUND
    }

    fun analyzeMonth(
        month: String,
        transactions: List<TransactionEntity>,
        monthlyBudgetPaise: Long,
        categoryLimitsPaise: Map<String, Long> = emptyMap(),
        alertThresholds: List<Int> = listOf(50, 75, 90, 100),
        today: LocalDate = LocalDate.now()
    ): FinancialSnapshot {
        val activeMonthTxns = transactions.filter { !it.isDeleted && it.date.startsWith(month) }

        val yearMonth = parseYearMonth(month, today)
        val totalDaysInMonth = yearMonth.lengthOfMonth()
        val todayStr = today.toString()

        val currentYm = YearMonth.from(today)
        val daysElapsed = when {
            yearMonth == currentYm -> today.dayOfMonth.coerceIn(1, totalDaysInMonth)
            yearMonth.isBefore(currentYm) -> totalDaysInMonth
            else -> 1
        }
        val daysRemaining = when {
            yearMonth == currentYm -> (totalDaysInMonth - today.dayOfMonth + 1).coerceAtLeast(1)
            yearMonth.isBefore(currentYm) -> 0
            else -> totalDaysInMonth
        }

        var totalExpensePaise = 0L
        var totalIncomePaise = 0L
        var totalRefundPaise = 0L
        var todayExpensePaise = 0L

        val outgoingTxns = mutableListOf<TransactionEntity>()
        val categoryTotals = mutableMapOf<String, Pair<Long, Int>>()
        val dailyTotals = LongArray(totalDaysInMonth + 1)

        for (txn in activeMonthTxns) {
            when (txn.type) {
                TransactionType.INCOME -> totalIncomePaise += txn.amountPaise
                TransactionType.REFUND -> totalRefundPaise += txn.amountPaise
                else -> {
                    totalExpensePaise += txn.amountPaise
                    outgoingTxns.add(txn)
                    if (txn.date == todayStr) {
                        todayExpensePaise += txn.amountPaise
                    }
                    val cat = txn.category.ifBlank { "Other" }
                    val prev = categoryTotals[cat] ?: (0L to 0)
                    categoryTotals[cat] = (prev.first + txn.amountPaise) to (prev.second + 1)

                    val day = txn.date.takeLast(2).toIntOrNull()
                    if (day != null && day in 1..totalDaysInMonth) {
                        dailyTotals[day] += txn.amountPaise
                    }
                }
            }
        }

        val netSavingsPaise = totalIncomePaise - totalExpensePaise
        val remainingBudgetPaise = if (monthlyBudgetPaise > 0) monthlyBudgetPaise - totalExpensePaise else 0L
        val utilizationPercent = if (monthlyBudgetPaise > 0) {
            (totalExpensePaise.toDouble() / monthlyBudgetPaise.toDouble()) * 100.0
        } else {
            0.0
        }

        val dailySafeAllowancePaise = if (monthlyBudgetPaise > 0 && remainingBudgetPaise > 0 && daysRemaining > 0) {
            (remainingBudgetPaise.toDouble() / daysRemaining.toDouble()).roundToLong()
        } else {
            0L
        }

        val avgDailySpendPaise = if (daysElapsed > 0) {
            (totalExpensePaise.toDouble() / daysElapsed.toDouble()).roundToLong()
        } else {
            0L
        }
        val projectedMonthEndPaise = avgDailySpendPaise * totalDaysInMonth

        val estimatedExhaustionDay = if (monthlyBudgetPaise > 0 && avgDailySpendPaise > 0 && totalExpensePaise < monthlyBudgetPaise) {
            val daysUntilZero = (remainingBudgetPaise / avgDailySpendPaise).toInt()
            val exhaustionDay = daysElapsed + daysUntilZero
            if (exhaustionDay <= totalDaysInMonth) exhaustionDay else null
        } else if (monthlyBudgetPaise > 0 && totalExpensePaise >= monthlyBudgetPaise) {
            daysElapsed
        } else {
            null
        }

        // Category breakdown including categories with limits but 0 spend
        val allCategoryKeys = (categoryTotals.keys + categoryLimitsPaise.keys).distinct()
        val categoryBreakdown = allCategoryKeys.map { cat ->
            val (spent, count) = categoryTotals[cat] ?: (0L to 0)
            val limit = categoryLimitsPaise[cat] ?: 0L
            val share = if (totalExpensePaise > 0) (spent.toDouble() / totalExpensePaise.toDouble()) * 100.0 else 0.0
            val limitUtil = if (limit > 0) (spent.toDouble() / limit.toDouble()) * 100.0 else 0.0
            CategoryBreakdownItem(
                category = cat,
                spentPaise = spent,
                count = count,
                sharePercent = share,
                limitPaise = limit,
                limitUtilizationPercent = limitUtil,
                isOverLimit = limit > 0 && spent > limit
            )
        }.sortedByDescending { it.spentPaise }

        val dailySeries = (1..totalDaysInMonth).map { day ->
            DailyPoint(
                dayOfMonth = day,
                date = "$month-${day.toString().padStart(2, '0')}",
                spentPaise = dailyTotals[day]
            )
        }

        val weeklyTotals = LongArray(5)
        for (day in 1..totalDaysInMonth) {
            val weekIdx = ((day - 1) / 7).coerceIn(0, 4)
            weeklyTotals[weekIdx] += dailyTotals[day]
        }
        val weeklySeries = (0..4).map { idx ->
            WeeklyPoint("W${idx + 1}", weeklyTotals[idx])
        }

        // Outlier / unusual spending detection (>= 2.5x median and >= ₹1,000)
        val unusualExpenses = detectUnusualTransactions(outgoingTxns)

        // Merchant-level breakdown
        val topMerchants = outgoingTxns
            .groupBy { (it.merchant ?: it.description).ifBlank { it.category }.trim() }
            .map { (merch, list) ->
                val total = list.sumOf { it.amountPaise }
                MerchantSummary(
                    merchant = merch,
                    spentPaise = total,
                    count = list.size,
                    avgTicketPaise = total / list.size.coerceAtLeast(1)
                )
            }
            .sortedByDescending { it.spentPaise }
            .take(6)

        // Constructive behavioral intelligence (small-purchase frequency & weekend spending pace)
        val behavioralPatterns = detectBehavioralPatterns(outgoingTxns)

        // Triggered budget threshold alerts
        val triggeredAlerts = evaluateBudgetAlerts(
            utilizationPercent = utilizationPercent,
            monthlyBudgetPaise = monthlyBudgetPaise,
            totalExpensePaise = totalExpensePaise,
            thresholds = alertThresholds
        )

        // Practical data-backed local recommendations
        val recommendations = buildRecommendations(
            totalExpensePaise = totalExpensePaise,
            monthlyBudgetPaise = monthlyBudgetPaise,
            remainingBudgetPaise = remainingBudgetPaise,
            daysRemaining = daysRemaining,
            dailySafeAllowancePaise = dailySafeAllowancePaise,
            utilizationPercent = utilizationPercent,
            estimatedExhaustionDay = estimatedExhaustionDay,
            totalDaysInMonth = totalDaysInMonth,
            categoryBreakdown = categoryBreakdown,
            unusualExpenses = unusualExpenses
        )

        return FinancialSnapshot(
            month = month,
            totalIncomePaise = totalIncomePaise,
            totalExpensePaise = totalExpensePaise,
            totalRefundPaise = totalRefundPaise,
            netSavingsPaise = netSavingsPaise,
            todayExpensePaise = todayExpensePaise,
            monthlyBudgetPaise = monthlyBudgetPaise,
            remainingBudgetPaise = remainingBudgetPaise,
            budgetUtilizationPercent = utilizationPercent,
            daysElapsed = daysElapsed,
            daysRemaining = daysRemaining,
            totalDaysInMonth = totalDaysInMonth,
            dailySafeAllowancePaise = dailySafeAllowancePaise,
            avgDailySpendPaise = avgDailySpendPaise,
            projectedMonthEndPaise = projectedMonthEndPaise,
            estimatedExhaustionDay = estimatedExhaustionDay,
            categoryBreakdown = categoryBreakdown,
            topMerchants = topMerchants,
            behavioralPatterns = behavioralPatterns,
            dailySeries = dailySeries,
            weeklySeries = weeklySeries,
            unusualExpenses = unusualExpenses,
            recommendations = recommendations,
            triggeredAlerts = triggeredAlerts
        )
    }

    fun detectUnusualTransactions(outgoing: List<TransactionEntity>): List<TransactionEntity> {
        if (outgoing.size < 3) return emptyList()
        val sorted = outgoing.map { it.amountPaise }.sorted()
        val median = if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
        }
        if (median <= 0) return emptyList()
        return outgoing.filter { it.amountPaise >= (median * 2.5).toLong() && it.amountPaise >= 100_000L }
            .sortedByDescending { it.amountPaise }
    }

    fun detectBehavioralPatterns(outgoing: List<TransactionEntity>): List<BehavioralPattern> {
        val patterns = mutableListOf<BehavioralPattern>()
        val smallTxns = outgoing.filter { it.amountPaise in 1L..30_000L } // <= ₹300
        if (smallTxns.size >= 5) {
            val totalSmall = smallTxns.sumOf { it.amountPaise }
            patterns.add(
                BehavioralPattern(
                    title = "Frequent Small Purchases",
                    detail = "${smallTxns.size} purchases under ₹300 added up to ${formatMoney(totalSmall)} this month."
                )
            )
        }

        val weekendTotals = mutableMapOf<String, Long>()
        val weekdayTotals = mutableMapOf<String, Long>()
        for (txn in outgoing) {
            val d = runCatching { LocalDate.parse(txn.date) }.getOrNull() ?: continue
            val isWeekend = d.dayOfWeek.value >= 6
            if (isWeekend) {
                weekendTotals[txn.date] = (weekendTotals[txn.date] ?: 0L) + txn.amountPaise
            } else {
                weekdayTotals[txn.date] = (weekdayTotals[txn.date] ?: 0L) + txn.amountPaise
            }
        }
        if (weekendTotals.isNotEmpty() && weekdayTotals.isNotEmpty()) {
            val avgWeekend = weekendTotals.values.sum() / weekendTotals.size
            val avgWeekday = weekdayTotals.values.sum() / weekdayTotals.size
            if (avgWeekday > 0 && avgWeekend >= (avgWeekday * 1.4).toLong()) {
                patterns.add(
                    BehavioralPattern(
                        title = "Higher Weekend Spending",
                        detail = "Weekend days average ${formatMoney(avgWeekend)}/day compared to ${formatMoney(avgWeekday)}/day on weekdays."
                    )
                )
            }
        }
        return patterns
    }

    fun evaluateAffordability(
        requestedPaise: Long,
        snapshot: FinancialSnapshot,
        currencyCode: String = "INR"
    ): AffordabilityResult {
        if (snapshot.monthlyBudgetPaise <= 0L) {
            return AffordabilityResult(
                requestedPaise = requestedPaise,
                canAffordWithinBudget = null,
                remainingAfterPaise = 0L,
                newDailySafeAllowancePaise = 0L,
                summary = "No monthly budget is configured yet for ${snapshot.month}. Your current net cashflow is ${formatMoney(snapshot.netSavingsPaise, currencyCode)}."
            )
        }
        val remainingAfter = snapshot.remainingBudgetPaise - requestedPaise
        val fits = remainingAfter >= 0L
        val newDaily = if (fits && snapshot.daysRemaining > 0) {
            (remainingAfter.toDouble() / snapshot.daysRemaining.toDouble()).roundToLong()
        } else 0L
        val msg = if (fits) {
            "Yes — ${formatMoney(requestedPaise, currencyCode)} fits within your ${snapshot.month} budget. You would still have ${formatMoney(remainingAfter, currencyCode)} remaining (${formatMoney(newDaily, currencyCode)}/day across ${snapshot.daysRemaining} days)."
        } else {
            "This purchase would exceed your ${snapshot.month} budget by ${formatMoney(abs(remainingAfter), currencyCode)}. Consider deferring it or trimming discretionary categories."
        }
        return AffordabilityResult(
            requestedPaise = requestedPaise,
            canAffordWithinBudget = fits,
            remainingAfterPaise = remainingAfter,
            newDailySafeAllowancePaise = newDaily,
            summary = msg
        )
    }

    fun evaluateBudgetAlerts(
        utilizationPercent: Double,
        monthlyBudgetPaise: Long,
        totalExpensePaise: Long,
        thresholds: List<Int>
    ): List<BudgetAlertEvent> {
        if (monthlyBudgetPaise <= 0) return emptyList()
        return thresholds.sorted().mapNotNull { threshold ->
            if (utilizationPercent >= threshold) {
                val isCritical = threshold >= 90
                val title = when {
                    threshold >= 100 -> "Monthly Budget Exceeded"
                    threshold >= 90 -> "Budget Critical (${threshold}%)"
                    else -> "Budget Milestone Reached (${threshold}%)"
                }
                val message = if (threshold >= 100) {
                    "You have spent ${formatMoney(totalExpensePaise)} against your ${formatMoney(monthlyBudgetPaise)} limit."
                } else {
                    "You have used ${String.format(Locale.US, "%.0f", utilizationPercent)}% of your ${formatMoney(monthlyBudgetPaise)} monthly budget."
                }
                BudgetAlertEvent(threshold, title, message, isCritical)
            } else {
                null
            }
        }
    }

    private fun buildRecommendations(
        totalExpensePaise: Long,
        monthlyBudgetPaise: Long,
        remainingBudgetPaise: Long,
        daysRemaining: Int,
        dailySafeAllowancePaise: Long,
        utilizationPercent: Double,
        estimatedExhaustionDay: Int?,
        totalDaysInMonth: Int,
        categoryBreakdown: List<CategoryBreakdownItem>,
        unusualExpenses: List<TransactionEntity>
    ): List<String> {
        val tips = mutableListOf<String>()

        if (monthlyBudgetPaise <= 0L) {
            tips.add("Set a monthly budget in the Budgets tab to unlock daily safe spending allowances and proactive alerts.")
        } else if (remainingBudgetPaise <= 0L) {
            tips.add("You are over budget by ${formatMoney(abs(remainingBudgetPaise))}. Pause discretionary expenses for the rest of the month.")
        } else if (daysRemaining > 0) {
            tips.add("Keep daily spending under ${formatMoney(dailySafeAllowancePaise)} across the remaining $daysRemaining days to stay on target.")
        }

        if (estimatedExhaustionDay != null && estimatedExhaustionDay < totalDaysInMonth && remainingBudgetPaise > 0) {
            tips.add("At your current pace, your monthly budget may run out around day $estimatedExhaustionDay of the month.")
        }

        val overLimitCats = categoryBreakdown.filter { it.isOverLimit }
        if (overLimitCats.isNotEmpty()) {
            val topOver = overLimitCats.first()
            tips.add("${topOver.category} has exceeded its category limit (${formatMoney(topOver.spentPaise)} / ${formatMoney(topOver.limitPaise)}).")
        } else {
            val topCat = categoryBreakdown.firstOrNull { it.spentPaise > 0 }
            if (topCat != null && topCat.sharePercent >= 40.0) {
                tips.add("${topCat.category} represents ${String.format(Locale.US, "%.0f", topCat.sharePercent)}% of your spending (${formatMoney(topCat.spentPaise)}). Setting a category cap can help balance outflow.")
            }
        }

        if (unusualExpenses.isNotEmpty()) {
            val biggest = unusualExpenses.first()
            tips.add("Unusual expense spotted: ${biggest.description.ifBlank { biggest.category }} (${formatMoney(biggest.amountPaise)}) is significantly above your typical transaction.")
        }

        if (tips.isEmpty() && totalExpensePaise > 0 && utilizationPercent < 75.0) {
            tips.add("Your spending pace is healthy and well within your monthly budget. Consider moving surplus funds into savings.")
        }

        return tips.take(4)
    }

    fun formatMoney(paise: Long, currencyCode: String = "INR"): String {
        val symbol = when (currencyCode.uppercase()) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            else -> "₹"
        }
        val negative = paise < 0
        val absRupees = abs(paise) / 100.0
        val formatted = String.format(Locale.US, "%,.2f", absRupees)
        return if (negative) "-$symbol$formatted" else "$symbol$formatted"
    }

    private fun parseYearMonth(month: String, fallback: LocalDate): YearMonth {
        return try {
            YearMonth.parse(month)
        } catch (_: Exception) {
            YearMonth.from(fallback)
        }
    }
}
