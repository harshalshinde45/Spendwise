package com.spendwise.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.spendwise.app.data.local.SpendWiseDatabase
import com.spendwise.app.data.preferences.SecureTokenStore
import com.spendwise.app.data.preferences.UserPreferencesRepository
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import java.time.LocalDate
import java.time.YearMonth

/**
 * Local offline-capable WorkManager job that sends a concise daily spending summary notification.
 */
class DailySummaryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val tokenStore = SecureTokenStore(applicationContext)
        val userId = tokenStore.userId ?: return Result.success()

        val prefsRepo = UserPreferencesRepository(applicationContext)
        val settings = prefsRepo.getSettingsOnce()
        if (!settings.notificationsEnabled || !settings.dailySummaryEnabled) {
            return Result.success()
        }

        val db = SpendWiseDatabase.getInstance(applicationContext)
        val month = YearMonth.now().toString()
        val txns = db.transactionDao().getForMonthSync(userId, "$month%")
        val budget = db.budgetDao().getForMonthSync(userId, month)

        val snapshot = FinancialIntelligenceEngine.analyzeMonth(
            month = month,
            transactions = txns,
            monthlyBudgetPaise = budget?.monthlyLimitPaise ?: 0L,
            today = LocalDate.now()
        )

        val todayFormatted = FinancialIntelligenceEngine.formatMoney(snapshot.todayExpensePaise, settings.currencyCode)
        val body = if (snapshot.monthlyBudgetPaise > 0) {
            val remaining = FinancialIntelligenceEngine.formatMoney(snapshot.remainingBudgetPaise, settings.currencyCode)
            "Today's spending: $todayFormatted • Remaining monthly budget: $remaining."
        } else {
            "Today's spending: $todayFormatted • Monthly total: ${FinancialIntelligenceEngine.formatMoney(snapshot.totalExpensePaise, settings.currencyCode)}."
        }

        NotificationHelper.notify(
            context = applicationContext,
            channelId = NotificationHelper.CHANNEL_DAILY_SUMMARY,
            notificationId = 2001,
            title = "SpendWise Daily Recap",
            body = body
        )

        return Result.success()
    }
}
