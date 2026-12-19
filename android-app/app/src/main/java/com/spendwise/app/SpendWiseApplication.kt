package com.spendwise.app

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.spendwise.app.data.local.SpendWiseDatabase
import com.spendwise.app.data.preferences.SecureTokenStore
import com.spendwise.app.data.preferences.UserPreferencesRepository
import com.spendwise.app.data.repository.AuthRepository
import com.spendwise.app.data.repository.FinanceRepository
import com.spendwise.app.notifications.DailySummaryWorker
import com.spendwise.app.notifications.NotificationHelper
import java.util.concurrent.TimeUnit

class SpendWiseApplication : Application() {

    lateinit var database: SpendWiseDatabase
        private set
    lateinit var tokenStore: SecureTokenStore
        private set
    lateinit var preferencesRepository: UserPreferencesRepository
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var financeRepository: FinanceRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        NotificationHelper.createChannels(this)

        database = SpendWiseDatabase.getInstance(this)
        tokenStore = SecureTokenStore(this)
        preferencesRepository = UserPreferencesRepository(this)
        authRepository = AuthRepository(this, tokenStore, preferencesRepository)
        financeRepository = FinanceRepository(this, database, tokenStore, preferencesRepository)

        scheduleDailySummaryWorker()
    }

    private fun scheduleDailySummaryWorker() {
        val dailyWork = PeriodicWorkRequestBuilder<DailySummaryWorker>(24, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "spendwise_daily_summary",
            ExistingPeriodicWorkPolicy.KEEP,
            dailyWork
        )
    }

    companion object {
        lateinit var instance: SpendWiseApplication
            private set
    }
}
