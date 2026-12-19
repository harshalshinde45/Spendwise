package com.spendwise.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.spendwise.app.data.local.SpendWiseDatabase
import com.spendwise.app.data.local.entity.NotificationLogEntity
import com.spendwise.app.data.preferences.SecureTokenStore
import com.spendwise.app.data.preferences.UserPreferencesRepository
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Local offline-capable WorkManager job that sends:
 * 1. A privacy-respecting daily spending summary notification (redacted on lockscreen by default).
 * 2. Upcoming subscription renewal reminders (within 3 days).
 * Also writes full entries to the encrypted in-app Notifications Center.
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
        if (!settings.notificationsEnabled) {
            return Result.success()
        }

        val db = SpendWiseDatabase.getInstance(applicationContext)
        val today = LocalDate.now()
        val month = YearMonth.from(today).toString()
        val txns = db.transactionDao().getForMonthSync(userId, "$month%")
        val budget = db.budgetDao().getForMonthSync(userId, month)

        val snapshot = FinancialIntelligenceEngine.analyzeMonth(
            month = month,
            transactions = txns,
            monthlyBudgetPaise = budget?.monthlyLimitPaise ?: 0L,
            today = today
        )

        if (settings.dailySummaryEnabled) {
            val todayFormatted = FinancialIntelligenceEngine.formatMoney(snapshot.todayExpensePaise, settings.currencyCode)
            val fullBody = if (snapshot.monthlyBudgetPaise > 0) {
                val remaining = FinancialIntelligenceEngine.formatMoney(snapshot.remainingBudgetPaise, settings.currencyCode)
                "Today's spending: $todayFormatted • Remaining monthly budget: $remaining."
            } else {
                "Today's spending: $todayFormatted • Monthly total: ${FinancialIntelligenceEngine.formatMoney(snapshot.totalExpensePaise, settings.currencyCode)}."
            }

            val previewBody = if (settings.hideNotificationAmounts) {
                "Your daily spending summary is ready. Open SpendWise to view details."
            } else {
                fullBody
            }

            db.notificationLogDao().insert(
                NotificationLogEntity(
                    userId = userId,
                    title = "Daily Spending Recap",
                    body = fullBody,
                    category = "BUDGET"
                )
            )

            NotificationHelper.notify(
                context = applicationContext,
                channelId = NotificationHelper.CHANNEL_DAILY_SUMMARY,
                notificationId = 2001,
                title = "SpendWise Daily Recap",
                body = previewBody
            )
        }

        // Check upcoming recurring subscriptions due within 3 days
        val subs = db.subscriptionDao().getAllSync(userId).filter { it.isActive }
        for (sub in subs) {
            val due = runCatching { LocalDate.parse(sub.nextDueDate) }.getOrNull() ?: continue
            val daysUntil = ChronoUnit.DAYS.between(today, due)
            if (daysUntil in 0L..3L) {
                val amtStr = FinancialIntelligenceEngine.formatMoney(sub.amountPaise, settings.currencyCode)
                val fullMsg = "${sub.name} ($amtStr) is due in $daysUntil day(s) on ${sub.nextDueDate}."
                val previewMsg = if (settings.hideNotificationAmounts) {
                    "Upcoming subscription renewal for ${sub.name} on ${sub.nextDueDate}."
                } else {
                    fullMsg
                }
                db.notificationLogDao().insert(
                    NotificationLogEntity(
                        userId = userId,
                        title = "Upcoming Renewal: ${sub.name}",
                        body = fullMsg,
                        category = "SUBSCRIPTION"
                    )
                )
                NotificationHelper.notify(
                    context = applicationContext,
                    channelId = NotificationHelper.CHANNEL_DAILY_SUMMARY,
                    notificationId = 2500 + (sub.clientId.hashCode() and 0xFF),
                    title = "Upcoming Renewal",
                    body = previewMsg
                )
            }
        }

        return Result.success()
    }
}
