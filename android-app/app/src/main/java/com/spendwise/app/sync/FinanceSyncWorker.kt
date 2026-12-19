package com.spendwise.app.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.spendwise.app.data.local.SpendWiseDatabase
import com.spendwise.app.data.local.entity.BudgetEntity
import com.spendwise.app.data.local.entity.SyncStatus
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.preferences.SecureTokenStore
import com.spendwise.app.data.preferences.UserPreferencesRepository
import com.spendwise.app.data.remote.BudgetPutRequest
import com.spendwise.app.data.remote.RetrofitClient
import com.spendwise.app.data.remote.SyncExpenseUpsertDto
import com.spendwise.app.data.remote.SyncExpensesRequest
import com.spendwise.app.notifications.NotificationHelper
import java.time.Instant
import java.time.YearMonth

/**
 * Offline-First Background Synchronization Worker.
 * 1. Pushes pending local upserts & deletes atomically to POST /api/expenses/sync.
 * 2. Resolves server-newer conflicts cleanly without losing data.
 * 3. Pushes dirty local budgets (including category limits) to PUT /api/budgets/:month.
 * 4. Pulls latest server expenses & current month budget and merges safely into Room
 *    without overwriting unsynced local pending changes.
 */
class FinanceSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val gson = Gson()

    override suspend fun doWork(): Result {
        val tokenStore = SecureTokenStore(applicationContext)
        val userId = tokenStore.userId
        if (!tokenStore.isLoggedIn() || userId.isNullOrBlank()) {
            return Result.success()
        }

        val prefsRepo = UserPreferencesRepository(applicationContext)
        val settings = prefsRepo.getSettingsOnce()
        val db = SpendWiseDatabase.getInstance(applicationContext)
        val api = RetrofitClient.createAuthenticatedApi(settings.backendUrl, tokenStore)

        return try {
            // 1. Push unsynced transactions (upserts + deletes)
            val unsyncedTxns = db.transactionDao().getUnsyncedForUser(userId)
            val upserts = unsyncedTxns.filter { !it.isDeleted }
            val deletes = unsyncedTxns.filter { it.isDeleted }

            if (upserts.isNotEmpty() || deletes.isNotEmpty()) {
                val request = SyncExpensesRequest(
                    upserts = upserts.map { txn ->
                        SyncExpenseUpsertDto(
                            clientId = txn.clientId,
                            serverId = txn.serverId,
                            amountPaise = txn.amountPaise,
                            category = txn.category,
                            date = txn.date,
                            description = txn.description,
                            transactionType = txn.type,
                            merchant = txn.merchant,
                            paymentMethod = txn.paymentMethod,
                            bank = txn.bank,
                            currency = txn.currency,
                            source = if (txn.source == "notification") "sms" else txn.source,
                            transactionReference = txn.transactionReference,
                            fingerprint = txn.fingerprint,
                            clientUpdatedAt = Instant.ofEpochMilli(txn.updatedAt).toString()
                        )
                    },
                    deletes = deletes.map { it.serverId ?: it.clientId }
                )

                val syncResponse = api.syncExpenses(request)
                val body = syncResponse.body()
                if (syncResponse.isSuccessful && body != null) {
                    // Mark successfully synced records
                    for (remote in body.synced) {
                        val cid = remote.clientId ?: continue
                        db.transactionDao().updateSyncState(
                            userId = userId,
                            clientId = cid,
                            status = SyncStatus.SYNCED,
                            serverId = remote.id
                        )
                    }
                    // Apply server-newer conflict resolutions
                    for (conflict in body.conflicts) {
                        val cid = conflict.clientId ?: continue
                        val srv = conflict.serverRecord ?: continue
                        db.transactionDao().upsert(
                            TransactionEntity(
                                clientId = cid,
                                serverId = srv.id,
                                userId = userId,
                                amountPaise = srv.amountPaise,
                                type = srv.transactionType,
                                category = srv.category,
                                date = srv.date,
                                description = srv.description,
                                merchant = srv.merchant,
                                paymentMethod = srv.paymentMethod,
                                bank = srv.bank,
                                currency = srv.currency,
                                source = srv.source,
                                transactionReference = srv.transactionReference,
                                fingerprint = srv.fingerprint,
                                syncStatus = SyncStatus.SYNCED,
                                isDeleted = false,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                    // Hard-purge locally soft-deleted records once server confirms
                    for (deleted in deletes) {
                        db.transactionDao().hardDelete(userId, deleted.clientId)
                    }
                } else if (syncResponse.code() in 400..499) {
                    for (txn in upserts) {
                        db.transactionDao().updateSyncState(userId, txn.clientId, SyncStatus.FAILED)
                    }
                    return Result.failure()
                } else {
                    return handleRetry(settings.notificationsEnabled)
                }
            }

            // 2. Push unsynced budgets
            val unsyncedBudgets = db.budgetDao().getUnsyncedForUser(userId)
            for (budget in unsyncedBudgets) {
                val catMap: Map<String, Long> = try {
                    val t = object : TypeToken<Map<String, Long>>() {}.type
                    gson.fromJson(budget.categoryLimitsJson, t) ?: emptyMap()
                } catch (_: Exception) {
                    emptyMap()
                }
                val res = api.saveBudget(
                    month = budget.month,
                    request = BudgetPutRequest(
                        amountPaise = budget.monthlyLimitPaise,
                        categoryLimits = catMap
                    )
                )
                if (res.isSuccessful) {
                    db.budgetDao().updateSyncStatus(userId, budget.month, SyncStatus.SYNCED)
                }
            }

            // 3. Pull remote expenses and merge cleanly (never overwrite unsynced local edits)
            val pullRes = api.getExpenses()
            val remoteList = pullRes.body()
            if (pullRes.isSuccessful && remoteList != null) {
                for (remote in remoteList) {
                    val serverId = remote.id ?: continue
                    val existingByClient = remote.clientId?.let { db.transactionDao().getByClientId(userId, it) }
                    val existingByServer = db.transactionDao().getByServerId(userId, serverId)
                    val existing = existingByClient ?: existingByServer

                    if (existing != null && existing.syncStatus != SyncStatus.SYNCED) {
                        continue // Protect unsynced local mutations
                    }

                    db.transactionDao().upsert(
                        TransactionEntity(
                            clientId = existing?.clientId ?: remote.clientId ?: serverId,
                            serverId = serverId,
                            userId = userId,
                            amountPaise = remote.amountPaise,
                            type = remote.transactionType,
                            category = remote.category,
                            date = remote.date,
                            description = remote.description,
                            merchant = remote.merchant,
                            paymentMethod = remote.paymentMethod,
                            bank = remote.bank,
                            currency = remote.currency,
                            source = remote.source,
                            transactionReference = remote.transactionReference,
                            fingerprint = remote.fingerprint,
                            syncStatus = SyncStatus.SYNCED,
                            isDeleted = false,
                            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }

            // 4. Pull current month budget if local has no unsynced edits
            val currentMonth = YearMonth.now().toString()
            val localBudget = db.budgetDao().getForMonthSync(userId, currentMonth)
            if (localBudget == null || localBudget.syncStatus == SyncStatus.SYNCED) {
                val budgetRes = api.getBudget(currentMonth)
                val remoteBudget = budgetRes.body()
                if (budgetRes.isSuccessful && remoteBudget != null && remoteBudget.isSet) {
                    db.budgetDao().upsert(
                        BudgetEntity(
                            userId = userId,
                            month = currentMonth,
                            monthlyLimitPaise = remoteBudget.amountPaise,
                            categoryLimitsJson = gson.toJson(remoteBudget.categoryLimits ?: emptyMap<String, Long>()),
                            syncStatus = SyncStatus.SYNCED,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }

            prefsRepo.setLastSyncTimestamp(System.currentTimeMillis())
            Result.success()
        } catch (_: Exception) {
            handleRetry(settings.notificationsEnabled)
        }
    }

    private fun handleRetry(notificationsEnabled: Boolean): Result {
        if (runAttemptCount >= 3 && notificationsEnabled) {
            NotificationHelper.notify(
                context = applicationContext,
                channelId = NotificationHelper.CHANNEL_SYNC_STATUS,
                notificationId = 3001,
                title = "SpendWise Sync Pending",
                body = "Your expenses are safely saved offline and will synchronize automatically once the server is reachable."
            )
        }
        return Result.retry()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "spendwise_offline_sync"
    }
}
