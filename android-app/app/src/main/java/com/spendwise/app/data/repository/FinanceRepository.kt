package com.spendwise.app.data.repository

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.spendwise.app.data.local.SpendWiseDatabase
import com.spendwise.app.data.local.entity.BudgetEntity
import com.spendwise.app.data.local.entity.DetectionStatus
import com.spendwise.app.data.local.entity.GoalEntity
import com.spendwise.app.data.local.entity.NotificationLogEntity
import com.spendwise.app.data.local.entity.PendingDetectionEntity
import com.spendwise.app.data.local.entity.SubscriptionEntity
import com.spendwise.app.data.local.entity.SyncStatus
import com.spendwise.app.data.local.entity.TransactionEntity
import com.spendwise.app.data.preferences.SecureTokenStore
import com.spendwise.app.data.preferences.UserPreferencesRepository
import com.spendwise.app.data.remote.AiAssistantRequest
import com.spendwise.app.data.remote.AiInsightsRequest
import com.spendwise.app.data.remote.AiInsightsResponse
import com.spendwise.app.data.remote.AuditEventDto
import com.spendwise.app.data.remote.DeleteAccountRequest
import com.spendwise.app.data.remote.RetrofitClient
import com.spendwise.app.data.remote.SessionItemDto
import com.spendwise.app.security.DatabaseKeyManager
import com.spendwise.app.detection.FingerprintGenerator
import com.spendwise.app.detection.TransactionParser
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.notifications.NotificationHelper
import com.spendwise.app.sync.FinanceSyncWorker
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Offline-First Single Source of Truth Repository.
 * Every write saves to Room IMMEDIATELY, triggers local intelligence/alert evaluation,
 * and enqueues background WorkManager synchronization when network is available.
 */
class FinanceRepository(
    private val context: Context,
    private val db: SpendWiseDatabase,
    private val tokenStore: SecureTokenStore,
    private val prefsRepo: UserPreferencesRepository
) {
    private val gson = Gson()

    fun observeAllTransactions(userId: String): Flow<List<TransactionEntity>> =
        db.transactionDao().observeAllForUser(userId)

    fun observeTransactionsForMonth(userId: String, month: String): Flow<List<TransactionEntity>> =
        db.transactionDao().observeForMonth(userId, "$month%")

    fun observeBudgetForMonth(userId: String, month: String): Flow<BudgetEntity?> =
        db.budgetDao().observeForMonth(userId, month)

    fun observePendingSyncCount(userId: String): Flow<Int> =
        db.transactionDao().observePendingCount(userId)

    fun observeFailedSyncCount(userId: String): Flow<Int> =
        db.transactionDao().observeFailedCount(userId)

    fun observePendingDetections(userId: String): Flow<List<PendingDetectionEntity>> =
        db.pendingDetectionDao().observePending(userId)

    fun observePendingDetectionCount(userId: String): Flow<Int> =
        db.pendingDetectionDao().observePendingCount(userId)

    fun observeGoals(userId: String): Flow<List<GoalEntity>> =
        db.goalDao().observeAllForUser(userId)

    fun observeSubscriptions(userId: String): Flow<List<SubscriptionEntity>> =
        db.subscriptionDao().observeAllForUser(userId)

    fun observeNotificationLogs(userId: String): Flow<List<NotificationLogEntity>> =
        db.notificationLogDao().observeAllForUser(userId)

    fun observeUnreadNotificationCount(userId: String): Flow<Int> =
        db.notificationLogDao().observeUnreadCount(userId)

    suspend fun saveGoalOfflineFirst(
        userId: String,
        existingClientId: String? = null,
        name: String,
        targetPaise: Long,
        savedPaise: Long,
        targetDate: String,
        category: String = "General",
        personalMessage: String = ""
    ) {
        val existing = existingClientId?.let { db.goalDao().getByClientId(userId, it) }
        val now = System.currentTimeMillis()
        db.goalDao().upsert(
            GoalEntity(
                clientId = existing?.clientId ?: UUID.randomUUID().toString(),
                serverId = existing?.serverId,
                userId = userId,
                name = name.trim(),
                targetPaise = targetPaise.coerceAtLeast(100L),
                savedPaise = savedPaise.coerceAtLeast(0L),
                targetDate = targetDate.trim(),
                personalMessage = personalMessage.trim(),
                category = category.ifBlank { "General" },
                syncStatus = SyncStatus.PENDING_SYNC,
                isDeleted = false,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
        scheduleBackgroundSync()
    }

    suspend fun contributeToGoalOfflineFirst(userId: String, clientId: String, deltaPaise: Long) {
        val existing = db.goalDao().getByClientId(userId, clientId) ?: return
        val newSaved = (existing.savedPaise + deltaPaise).coerceAtLeast(0L)
        db.goalDao().upsert(
            existing.copy(
                savedPaise = newSaved,
                syncStatus = SyncStatus.PENDING_SYNC,
                updatedAt = System.currentTimeMillis()
            )
        )
        if (newSaved >= existing.targetPaise && existing.savedPaise < existing.targetPaise) {
            logAndNotify(userId, "Savings Goal Achieved", "You reached 100% of your '${existing.name}' goal!", "GOAL")
        }
        scheduleBackgroundSync()
    }

    suspend fun deleteGoalOfflineFirst(userId: String, clientId: String) {
        val existing = db.goalDao().getByClientId(userId, clientId) ?: return
        if (existing.serverId.isNullOrBlank()) {
            db.goalDao().hardDelete(userId, clientId)
        } else {
            db.goalDao().markSoftDeleted(userId, clientId)
            scheduleBackgroundSync()
        }
    }

    suspend fun saveSubscriptionOfflineFirst(
        userId: String,
        existingClientId: String? = null,
        name: String,
        merchant: String,
        amountPaise: Long,
        billingCycle: String,
        nextDueDate: String,
        category: String,
        isActive: Boolean = true,
        autoDetected: Boolean = false
    ) {
        val existing = existingClientId?.let { db.subscriptionDao().getByClientId(userId, it) }
        val now = System.currentTimeMillis()
        db.subscriptionDao().upsert(
            SubscriptionEntity(
                clientId = existing?.clientId ?: UUID.randomUUID().toString(),
                serverId = existing?.serverId,
                userId = userId,
                name = name.trim(),
                merchant = merchant.trim().ifBlank { name.trim() },
                amountPaise = amountPaise.coerceAtLeast(1L),
                billingCycle = billingCycle,
                nextDueDate = nextDueDate.trim(),
                category = category.ifBlank { "Entertainment" },
                isActive = isActive,
                autoDetected = existing?.autoDetected ?: autoDetected,
                syncStatus = SyncStatus.PENDING_SYNC,
                isDeleted = false,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
        )
        scheduleBackgroundSync()
    }

    suspend fun deleteSubscriptionOfflineFirst(userId: String, clientId: String) {
        val existing = db.subscriptionDao().getByClientId(userId, clientId) ?: return
        if (existing.serverId.isNullOrBlank()) {
            db.subscriptionDao().hardDelete(userId, clientId)
        } else {
            db.subscriptionDao().markSoftDeleted(userId, clientId)
            scheduleBackgroundSync()
        }
    }

    suspend fun markAllNotificationsRead(userId: String) {
        db.notificationLogDao().markAllRead(userId)
    }

    suspend fun clearNotificationLogs(userId: String) {
        db.notificationLogDao().deleteAllForUser(userId)
    }

    suspend fun logAndNotify(
        userId: String,
        title: String,
        body: String,
        category: String,
        redactedLockscreenBody: String? = null
    ) {
        db.notificationLogDao().insert(
            NotificationLogEntity(
                userId = userId,
                title = title,
                body = body,
                category = category
            )
        )
        val settings = prefsRepo.getSettingsOnce()
        if (settings.notificationsEnabled) {
            val shownBody = if (settings.hideNotificationAmounts && !redactedLockscreenBody.isNullOrBlank()) {
                redactedLockscreenBody
            } else {
                body
            }
            NotificationHelper.notify(
                context = context,
                channelId = if (category == "BUDGET" || category == "UNUSUAL") {
                    NotificationHelper.CHANNEL_BUDGET_ALERTS
                } else {
                    NotificationHelper.CHANNEL_SYNC_STATUS
                },
                notificationId = (System.currentTimeMillis() % 100_000L).toInt() + 4000,
                title = title,
                body = shownBody
            )
        }
    }

    suspend fun fetchActiveSessions(): Result<List<SessionItemDto>> {
        return try {
            val api = RetrofitClient.createAuthenticatedApi(prefsRepo.getSettingsOnce().backendUrl, tokenStore)
            val res = api.listSessions()
            val body = res.body()
            if (res.isSuccessful && body != null) Result.success(body.sessions)
            else Result.failure(Exception(parseError(res.errorBody()?.string(), "Unable to fetch sessions.")))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Offline — sessions unavailable."))
        }
    }

    suspend fun revokeRemoteSession(familyId: String): Result<String> {
        return try {
            val api = RetrofitClient.createAuthenticatedApi(prefsRepo.getSettingsOnce().backendUrl, tokenStore)
            val res = api.revokeSession(familyId)
            if (res.isSuccessful) Result.success("Session revoked.")
            else Result.failure(Exception(parseError(res.errorBody()?.string(), "Failed to revoke session.")))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Network error while revoking session."))
        }
    }

    suspend fun logoutAllDevices(): Result<String> {
        return try {
            val api = RetrofitClient.createAuthenticatedApi(prefsRepo.getSettingsOnce().backendUrl, tokenStore)
            val res = api.logoutAllSessions()
            if (res.isSuccessful) Result.success("All sessions revoked.")
            else Result.failure(Exception(parseError(res.errorBody()?.string(), "Failed to revoke all sessions.")))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Network error."))
        }
    }

    suspend fun fetchSecurityAuditLog(): Result<List<AuditEventDto>> {
        return try {
            val api = RetrofitClient.createAuthenticatedApi(prefsRepo.getSettingsOnce().backendUrl, tokenStore)
            val res = api.getAuditLog()
            val body = res.body()
            if (res.isSuccessful && body != null) Result.success(body.events)
            else Result.failure(Exception(parseError(res.errorBody()?.string(), "Unable to fetch audit log.")))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Offline — audit log unavailable."))
        }
    }

    suspend fun exportAllFinancialDataJson(userId: String): Result<String> {
        return try {
            val api = RetrofitClient.createAuthenticatedApi(prefsRepo.getSettingsOnce().backendUrl, tokenStore)
            val res = api.exportPrivacyData()
            val raw = res.body()?.string()
            if (res.isSuccessful && !raw.isNullOrBlank()) {
                Result.success(raw)
            } else {
                // Offline fallback: export verified local encrypted Room snapshot
                Result.success(buildLocalJsonExport(userId))
            }
        } catch (_: Exception) {
            Result.success(buildLocalJsonExport(userId))
        }
    }

    private suspend fun buildLocalJsonExport(userId: String): String {
        val txns = db.transactionDao().getForMonthSync(userId, "%")
        val goals = db.goalDao().getAllSync(userId)
        val subs = db.subscriptionDao().getAllSync(userId)
        val payload = mapOf(
            "exportedAt" to java.time.Instant.now().toString(),
            "source" to "local_encrypted_room_snapshot",
            "transactionsCount" to txns.size,
            "goalsCount" to goals.size,
            "subscriptionsCount" to subs.size,
            "transactions" to txns,
            "goals" to goals,
            "subscriptions" to subs
        )
        return gson.toJson(payload)
    }

    suspend fun deleteAccountPermanently(userId: String, password: String): Result<String> {
        return try {
            val api = RetrofitClient.createAuthenticatedApi(prefsRepo.getSettingsOnce().backendUrl, tokenStore)
            val res = api.deleteAccount(DeleteAccountRequest(password = password))
            if (!res.isSuccessful) {
                return Result.failure(Exception(parseError(res.errorBody()?.string(), "Account deletion failed.")))
            }
            // Purge all local encrypted Room records, preferences, and tokens
            db.clearAllUserData(userId)
            prefsRepo.clearAllUserPreferences()
            tokenStore.wipeAll()
            DatabaseKeyManager.wipeKey(context)
            Result.success("Account and all cloud + local financial records permanently deleted.")
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Internet connection required to permanently delete cloud account."))
        }
    }

    suspend fun saveTransactionOfflineFirst(
        userId: String,
        existingClientId: String? = null,
        amountPaise: Long,
        type: String,
        category: String,
        date: String,
        description: String,
        merchant: String? = null,
        paymentMethod: String = "OTHER",
        bank: String? = null,
        currency: String = "INR",
        source: String = "manual",
        transactionReference: String? = null,
        fingerprint: String? = null
    ): TransactionEntity {
        val now = System.currentTimeMillis()
        val existing = existingClientId?.let { db.transactionDao().getByClientId(userId, it) }

        val effectiveClientId = existing?.clientId ?: UUID.randomUUID().toString()
        val effectiveFingerprint = fingerprint ?: existing?.fingerprint ?: FingerprintGenerator.generate(
            amountPaise = amountPaise,
            type = type,
            merchant = merchant ?: description.ifBlank { category },
            paymentMethod = paymentMethod,
            date = date,
            rawSender = source.uppercase()
        )

        val entity = TransactionEntity(
            clientId = effectiveClientId,
            serverId = existing?.serverId,
            userId = userId,
            amountPaise = amountPaise,
            type = type,
            category = category,
            date = date,
            description = description.trim(),
            merchant = merchant?.trim()?.ifBlank { null },
            paymentMethod = paymentMethod,
            bank = bank,
            currency = currency,
            source = existing?.source ?: source,
            transactionReference = transactionReference ?: existing?.transactionReference,
            fingerprint = effectiveFingerprint,
            syncStatus = SyncStatus.PENDING_SYNC,
            isDeleted = false,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )

        // 1. Save immediately in Room (works 100% offline)
        db.transactionDao().upsert(entity)

        // 2. Evaluate local budget threshold alerts & unusual spending notifications offline
        evaluateLocalAlerts(userId, date.take(7), entity)

        // 3. Schedule background WorkManager sync
        scheduleBackgroundSync()

        return entity
    }

    suspend fun deleteTransactionOfflineFirst(userId: String, clientId: String) {
        val existing = db.transactionDao().getByClientId(userId, clientId) ?: return
        if (existing.serverId.isNullOrBlank()) {
            // Never synced to server yet -> safe to delete locally
            db.transactionDao().hardDelete(userId, clientId)
        } else {
            // Soft-delete locally and sync deletion to backend
            db.transactionDao().markSoftDeleted(userId, clientId)
            scheduleBackgroundSync()
        }
    }

    suspend fun saveBudgetOfflineFirst(
        userId: String,
        month: String,
        monthlyLimitPaise: Long,
        categoryLimits: Map<String, Long>
    ) {
        val entity = BudgetEntity(
            userId = userId,
            month = month,
            monthlyLimitPaise = monthlyLimitPaise.coerceAtLeast(0L),
            categoryLimitsJson = gson.toJson(categoryLimits),
            syncStatus = SyncStatus.PENDING_SYNC,
            updatedAt = System.currentTimeMillis()
        )
        db.budgetDao().upsert(entity)
        scheduleBackgroundSync()
    }

    fun parseCategoryLimits(json: String?): Map<String, Long> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val type = object : TypeToken<Map<String, Long>>() {}.type
            gson.fromJson(json, type) ?: emptyMap()
        } catch (_: Exception) {
            emptyMap()
        }
    }

    suspend fun confirmPendingDetection(
        userId: String,
        detection: PendingDetectionEntity,
        editedAmountPaise: Long = detection.amountPaise,
        editedCategory: String = detection.category,
        editedMerchant: String = detection.merchant,
        editedType: String = detection.type,
        editedDate: String = detection.date
    ) {
        saveTransactionOfflineFirst(
            userId = userId,
            amountPaise = editedAmountPaise,
            type = editedType,
            category = editedCategory,
            date = editedDate,
            description = "$editedMerchant (${detection.paymentMethod})",
            merchant = editedMerchant,
            paymentMethod = detection.paymentMethod,
            bank = detection.bank,
            currency = detection.currency,
            source = "sms",
            transactionReference = detection.transactionReference,
            fingerprint = detection.fingerprint
        )
        db.pendingDetectionDao().updateStatus(userId, detection.id, DetectionStatus.CONFIRMED)
    }

    suspend fun rejectPendingDetection(userId: String, detectionId: String) {
        db.pendingDetectionDao().updateStatus(userId, detectionId, DetectionStatus.REJECTED)
    }

    /**
     * Play-Protect-compliant on-device parser for user-shared or user-pasted bank/UPI messages.
     * Raw text is discarded immediately after extraction and never stored or uploaded.
     */
    suspend fun stageSharedOrPastedTransaction(
        userId: String,
        rawText: String,
        sourceLabel: String = "share"
    ): Result<PendingDetectionEntity> {
        val extracted = TransactionParser.parseSharedOrPastedText(rawText)
            ?: return Result.failure(
                Exception("Could not detect a completed financial transaction. OTPs, failed payments, and non-transaction texts are ignored.")
            )

        val dupCount = db.transactionDao().countPotentialDuplicates(
            userId = userId,
            reference = extracted.transactionReference,
            fingerprint = extracted.fingerprint
        )

        val entity = PendingDetectionEntity(
            userId = userId,
            amountPaise = extracted.amountPaise,
            type = extracted.type,
            category = extracted.category,
            merchant = extracted.merchant,
            paymentMethod = extracted.paymentMethod,
            bank = extracted.bank,
            currency = extracted.currency,
            date = extracted.date,
            transactionReference = extracted.transactionReference,
            fingerprint = extracted.fingerprint,
            rawSender = extracted.rawSender,
            detectionSource = sourceLabel,
            possibleDuplicate = dupCount > 0,
            confidenceScore = extracted.confidenceScore,
            detectedAt = System.currentTimeMillis()
        )
        db.pendingDetectionDao().insert(entity)
        return Result.success(entity)
    }

    /**
     * Core automatic notification capture pipeline.
     * Parses bank/UPI notifications on-device, prevents dual-notification duplicates
     * (e.g., GPay + Bank SMS firing within 3 minutes for the same spend), and either:
     * - Automatically records the transaction into Room + triggers WorkManager sync (default), OR
     * - Stages it in the Pending Review queue if the user turned off Auto-Record.
     */
    suspend fun processIncomingNotification(
        userId: String,
        packageName: String,
        title: String,
        text: String,
        bigText: String = "",
        postTime: Long = System.currentTimeMillis(),
        forceIgnoreSettingToggle: Boolean = false
    ): Result<String> {
        val settings = prefsRepo.getSettingsOnce()
        if (!forceIgnoreSettingToggle && !settings.notificationDetectionEnabled) {
            return Result.failure(Exception("Automatic notification scanning is turned off in Settings."))
        }

        val extracted = TransactionParser.parseNotification(
            packageName = packageName,
            title = title,
            text = text,
            bigText = bigText,
            receivedTimestampMs = postTime
        ) ?: return Result.failure(Exception("Notification is not a completed financial transaction."))

        // Deduplicate against pending detections
        if (db.pendingDetectionDao().countByFingerprint(userId, extracted.fingerprint) > 0) {
            return Result.failure(Exception("Duplicate transaction already queued for review."))
        }

        // Deduplicate against saved transactions (exact ref, fingerprint, OR same amount+type within 3 minutes
        // to handle dual notifications where both GPay and HDFC Bank SMS notify for the same UPI payment)
        val exactDupCount = db.transactionDao().countPotentialDuplicates(
            userId = userId,
            reference = extracted.transactionReference,
            fingerprint = extracted.fingerprint
        )
        val threeMinutesAgo = System.currentTimeMillis() - (3L * 60L * 1000L)
        val dualNotifDupCount = db.transactionDao().countRecentSameAmount(
            userId = userId,
            amountPaise = extracted.amountPaise,
            type = extracted.type,
            sinceTimestamp = threeMinutesAgo
        )
        if (exactDupCount > 0 || dualNotifDupCount > 0) {
            return Result.failure(Exception("Duplicate transaction ignored (already recorded)."))
        }

        val formattedAmount = FinancialIntelligenceEngine.formatMoney(extracted.amountPaise, settings.currencyCode)

        return if (settings.autoRecordDetectedSpends) {
            saveTransactionOfflineFirst(
                userId = userId,
                amountPaise = extracted.amountPaise,
                type = extracted.type,
                category = extracted.category,
                date = extracted.date,
                description = "${extracted.merchant} (${extracted.paymentMethod})",
                merchant = extracted.merchant,
                paymentMethod = extracted.paymentMethod,
                bank = extracted.bank,
                currency = extracted.currency,
                source = "sms",
                transactionReference = extracted.transactionReference,
                fingerprint = extracted.fingerprint
            )
            logAndNotify(
                userId = userId,
                title = "Auto-Recorded $formattedAmount",
                body = "${extracted.merchant} • ${extracted.category} (${extracted.bank}) saved & queued for cloud sync.",
                category = "DETECTION",
                redactedLockscreenBody = "New ${extracted.category} transaction at ${extracted.merchant} recorded automatically."
            )
            Result.success("Auto-recorded $formattedAmount at ${extracted.merchant} (${extracted.category}).")
        } else {
            val pending = PendingDetectionEntity(
                userId = userId,
                amountPaise = extracted.amountPaise,
                type = extracted.type,
                category = extracted.category,
                merchant = extracted.merchant,
                paymentMethod = extracted.paymentMethod,
                bank = extracted.bank,
                currency = extracted.currency,
                date = extracted.date,
                transactionReference = extracted.transactionReference,
                fingerprint = extracted.fingerprint,
                rawSender = extracted.rawSender,
                detectionSource = "notification",
                possibleDuplicate = false,
                confidenceScore = extracted.confidenceScore,
                detectedAt = postTime
            )
            db.pendingDetectionDao().insert(pending)
            if (settings.notificationsEnabled) {
                NotificationHelper.notify(
                    context = context,
                    channelId = NotificationHelper.CHANNEL_SYNC_STATUS,
                    notificationId = (postTime % 100_000L).toInt() + 3000,
                    title = "Detected $formattedAmount Spend",
                    body = "${extracted.merchant} (${extracted.bank}) — open SpendWise Review to confirm."
                )
            }
            Result.success("Detected $formattedAmount at ${extracted.merchant} — staged in Review Queue.")
        }
    }

    suspend fun fetchAiInsights(month: String): Result<AiInsightsResponse> {
        return try {
            val baseUrl = prefsRepo.getSettingsOnce().backendUrl
            val api = RetrofitClient.createAuthenticatedApi(baseUrl, tokenStore)
            val response = api.getAiInsights(AiInsightsRequest(month))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                Result.failure(Exception(parseError(response.errorBody()?.string(), "AI insights unavailable.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Offline — showing local intelligence instead."))
        }
    }

    suspend fun askAiAssistant(question: String, month: String): Result<String> {
        return try {
            val baseUrl = prefsRepo.getSettingsOnce().backendUrl
            val api = RetrofitClient.createAuthenticatedApi(baseUrl, tokenStore)
            val response = api.askAiAssistant(AiAssistantRequest(question = question, month = month))
            val body = response.body()
            if (response.isSuccessful && body != null && body.reply.isNotBlank()) {
                Result.success(body.reply)
            } else {
                Result.failure(Exception(parseError(response.errorBody()?.string(), "AI assistant unavailable.")))
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Offline — AI assistant requires internet."))
        }
    }

    fun scheduleBackgroundSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<FinanceSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            FinanceSyncWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    private suspend fun evaluateLocalAlerts(userId: String, month: String, latestTxn: TransactionEntity) {
        val settings = prefsRepo.getSettingsOnce()
        if (!settings.notificationsEnabled) return

        val monthTxns = db.transactionDao().getForMonthSync(userId, "$month%")
        val budget = db.budgetDao().getForMonthSync(userId, month)
        val snapshot = FinancialIntelligenceEngine.analyzeMonth(
            month = month,
            transactions = monthTxns,
            monthlyBudgetPaise = budget?.monthlyLimitPaise ?: 0L,
            categoryLimitsPaise = parseCategoryLimits(budget?.categoryLimitsJson),
            alertThresholds = settings.budgetAlertThresholds,
            today = LocalDate.now()
        )

        val highestAlert = snapshot.triggeredAlerts.maxByOrNull { it.thresholdPercent }
        if (highestAlert != null) {
            val alertedMap = try {
                JSONObject(settings.lastAlertedThresholdsJson)
            } catch (_: Exception) {
                JSONObject()
            }
            val key = "${userId}_$month"
            val prevThreshold = alertedMap.optInt(key, 0)
            if (highestAlert.thresholdPercent > prevThreshold) {
                alertedMap.put(key, highestAlert.thresholdPercent)
                prefsRepo.setLastAlertedThresholdsJson(alertedMap.toString())
                logAndNotify(
                    userId = userId,
                    title = highestAlert.title,
                    body = highestAlert.message,
                    category = "BUDGET",
                    redactedLockscreenBody = "You reached ${highestAlert.thresholdPercent}% of your monthly budget. Open SpendWise to review."
                )
            }
        }

        // Notify if the newly recorded expense is an unusual spending outlier
        if (snapshot.unusualExpenses.any { it.clientId == latestTxn.clientId }) {
            logAndNotify(
                userId = userId,
                title = "Unusual Expense Detected",
                body = "${latestTxn.description.ifBlank { latestTxn.category }} (${FinancialIntelligenceEngine.formatMoney(latestTxn.amountPaise, settings.currencyCode)}) is significantly above your typical expense this month.",
                category = "UNUSUAL",
                redactedLockscreenBody = "An unusual ${latestTxn.category} expense was recorded. Open SpendWise to review."
            )
        }
    }

    private fun parseError(raw: String?, fallback: String): String {
        if (raw.isNullOrBlank()) return fallback
        return try {
            JSONObject(raw).optString("message").ifBlank { fallback }
        } catch (_: Exception) {
            fallback
        }
    }
}
