package com.spendwise.companion.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.spendwise.companion.data.api.ApiClient
import com.spendwise.companion.data.local.PreferencesManager
import com.spendwise.companion.data.model.ImportRequest

class TransactionSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = PreferencesManager(applicationContext)

        val token = prefs.authToken
        if (token.isNullOrBlank()) {
            return Result.failure()
        }

        val pending = prefs.getPendingTransactions()
        if (pending.isEmpty()) {
            return Result.success()
        }

        return try {
            val api = ApiClient.getApi(prefs.backendUrl)
            val response = api.importTransactions(
                token = "Bearer $token",
                request = ImportRequest(
                    deviceId = prefs.deviceId,
                    deviceName = android.os.Build.MODEL,
                    transactions = pending
                )
            )

            if (response.isSuccessful && response.body() != null) {
                val result = response.body()!!
                // Clear the successfully uploaded items
                val syncedFingerprints = pending.map { it.fingerprint }.toSet()
                prefs.clearPendingTransactions(syncedFingerprints)

                prefs.lastSyncTimestamp = System.currentTimeMillis()
                prefs.totalImportedCount += result.imported
                Result.success()
            } else if (response.code() == 401) {
                // Token expired or revoked by website disconnect -> wipe local credentials immediately
                prefs.clearSession()
                Result.failure()
            } else if (response.code() in 400..499) {
                // Other client validation error -> do not retry
                Result.failure()
            } else {
                // Server error (5xx) -> Safe retry
                Result.retry()
            }
        } catch (e: Exception) {
            // Network failure -> Safe retry with exponential backoff
            Result.retry()
        }
    }
}
