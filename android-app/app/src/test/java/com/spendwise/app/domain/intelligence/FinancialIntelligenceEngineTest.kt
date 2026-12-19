package com.spendwise.app.domain.intelligence

import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.local.entity.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FinancialIntelligenceEngineTest {

    @Test
    fun calculatesDailySafeAllowanceAccurately() {
        // Prompt example: ₹8,000 remaining for 12 days -> ₹666.67/day (66667 paise)
        val today = LocalDate.of(2026, 12, 20) // Dec has 31 days -> 31 - 20 + 1 = 12 days remaining
        val txns = listOf(
            TransactionEntity(
                userId = "u1",
                amountPaise = 200_000L, // ₹2,000 spent
                type = TransactionType.EXPENSE,
                category = "Food",
                date = "2026-12-10"
            )
        )

        val snap = FinancialIntelligenceEngine.analyzeMonth(
            month = "2026-12",
            transactions = txns,
            monthlyBudgetPaise = 1_000_000L, // ₹10,000 budget -> ₹8,000 remaining
            today = today
        )

        assertEquals(12, snap.daysRemaining)
        assertEquals(800_000L, snap.remainingBudgetPaise)
        assertEquals(66_667L, snap.dailySafeAllowancePaise)
    }

    @Test
    fun excludesRefundsAndIncomeFromExpensesAndComputesNetSavings() {
        val today = LocalDate.of(2026, 12, 15)
        val txns = listOf(
            TransactionEntity(userId = "u1", amountPaise = 500_000L, type = TransactionType.INCOME, category = "Other", date = "2026-12-01"),
            TransactionEntity(userId = "u1", amountPaise = 100_000L, type = TransactionType.EXPENSE, category = "Food", date = "2026-12-05"),
            TransactionEntity(userId = "u1", amountPaise = 50_000L, type = TransactionType.REFUND, category = "Food", date = "2026-12-06"),
            TransactionEntity(userId = "u1", amountPaise = 20_000L, type = TransactionType.EXPENSE, category = "Transport", date = "2026-12-15")
        )

        val snap = FinancialIntelligenceEngine.analyzeMonth(
            month = "2026-12",
            transactions = txns,
            monthlyBudgetPaise = 200_000L,
            today = today
        )

        assertEquals(500_000L, snap.totalIncomePaise)
        assertEquals(120_000L, snap.totalExpensePaise)
        assertEquals(50_000L, snap.totalRefundPaise)
        assertEquals(380_000L, snap.netSavingsPaise)
        assertEquals(20_000L, snap.todayExpensePaise)
    }

    @Test
    fun triggersConfiguredBudgetAlertsAt50_75_90_100Percent() {
        val txns = listOf(
            TransactionEntity(userId = "u1", amountPaise = 920_000L, type = TransactionType.EXPENSE, category = "Shopping", date = "2026-12-10")
        )

        val snap = FinancialIntelligenceEngine.analyzeMonth(
            month = "2026-12",
            transactions = txns,
            monthlyBudgetPaise = 1_000_000L,
            alertThresholds = listOf(50, 75, 90, 100),
            today = LocalDate.of(2026, 12, 15)
        )

        val thresholds = snap.triggeredAlerts.map { it.thresholdPercent }
        assertEquals(listOf(50, 75, 90), thresholds)
        assertTrue(snap.triggeredAlerts.last().isCritical)
    }

    @Test
    fun flagsCategoryOverLimitAndUnusualOutlier() {
        val txns = listOf(
            TransactionEntity(userId = "u1", amountPaise = 20_000L, type = TransactionType.EXPENSE, category = "Food", date = "2026-12-01"),
            TransactionEntity(userId = "u1", amountPaise = 25_000L, type = TransactionType.EXPENSE, category = "Food", date = "2026-12-02"),
            TransactionEntity(userId = "u1", amountPaise = 30_000L, type = TransactionType.EXPENSE, category = "Food", date = "2026-12-03"),
            TransactionEntity(userId = "u1", amountPaise = 250_000L, type = TransactionType.EXPENSE, category = "Shopping", date = "2026-12-04", description = "Headphones")
        )

        val snap = FinancialIntelligenceEngine.analyzeMonth(
            month = "2026-12",
            transactions = txns,
            monthlyBudgetPaise = 500_000L,
            categoryLimitsPaise = mapOf("Shopping" to 100_000L),
            today = LocalDate.of(2026, 12, 10)
        )

        val shopping = snap.categoryBreakdown.first { it.category == "Shopping" }
        assertTrue(shopping.isOverLimit)
        assertFalse(snap.unusualExpenses.isEmpty())
        assertEquals("Headphones", snap.unusualExpenses.first().description)
    }

    @Test
    fun evaluatesMerchantLeaderboardBehavioralPatternsAndAffordability() {
        val txns = listOf(
            TransactionEntity(userId = "u1", amountPaise = 15_000L, type = TransactionType.EXPENSE, category = "Food", date = "2026-12-01", merchant = "Chai Point"),
            TransactionEntity(userId = "u1", amountPaise = 15_000L, type = TransactionType.EXPENSE, category = "Food", date = "2026-12-02", merchant = "Chai Point"),
            TransactionEntity(userId = "u1", amountPaise = 20_000L, type = TransactionType.EXPENSE, category = "Food", date = "2026-12-03", merchant = "Swiggy"),
            TransactionEntity(userId = "u1", amountPaise = 25_000L, type = TransactionType.EXPENSE, category = "Food", date = "2026-12-04", merchant = "Swiggy"),
            TransactionEntity(userId = "u1", amountPaise = 25_000L, type = TransactionType.EXPENSE, category = "Food", date = "2026-12-05", merchant = "Swiggy")
        )
        val snap = FinancialIntelligenceEngine.analyzeMonth(
            month = "2026-12",
            transactions = txns,
            monthlyBudgetPaise = 500_000L, // ₹5,000 budget, ₹1,000 spent -> ₹4,000 remaining
            today = LocalDate.of(2026, 12, 22) // 10 days remaining
        )

        assertEquals("Swiggy", snap.topMerchants.first().merchant)
        assertEquals(70_000L, snap.topMerchants.first().spentPaise)
        assertTrue(snap.behavioralPatterns.any { it.title == "Frequent Small Purchases" })

        val affordable = FinancialIntelligenceEngine.evaluateAffordability(200_000L, snap)
        assertEquals(true, affordable.canAffordWithinBudget)
        assertEquals(200_000L, affordable.remainingAfterPaise)
        assertEquals(20_000L, affordable.newDailySafeAllowancePaise)

        val unaffordable = FinancialIntelligenceEngine.evaluateAffordability(600_000L, snap)
        assertEquals(false, unaffordable.canAffordWithinBudget)
    }
}
