package com.spendwise.companion.sms

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import com.spendwise.companion.data.local.PreferencesManager
import com.spendwise.companion.sync.TransactionSyncWorker

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val prefs = PreferencesManager(context)

        // 1. Mandatory guard: User must be authenticated
        if (!prefs.isLoggedIn()) return

        // 2. Mandatory guard: SMS Tracking must be explicitly enabled by user
        if (!prefs.isSmsTrackingEnabled) return

        // 3. Mandatory guard: Runtime permission must be currently granted
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            // Permission revoked outside app; disable tracking state
            prefs.isSmsTrackingEnabled = false
            return
        }

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Group multipart messages by originating address
        val groupedBySender = messages.groupBy { it.originatingAddress.orEmpty() }

        for ((sender, partList) in groupedBySender) {
            if (sender.isBlank()) continue

            // Concat multi-part message bodies
            val fullBody = partList.joinToString("") { it.messageBody.orEmpty() }
            val timestamp = partList.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()

            // Deterministic two-stage filtering & extraction
            val transaction = TransactionParser.parse(
                sender = sender,
                body = fullBody,
                smsReceivedTimestampMs = timestamp
            )

            if (transaction != null) {
                // Store in recent list for UI feedback
                prefs.addRecentTransaction(transaction)

                // Enqueue for secure backend synchronization
                prefs.enqueuePendingTransactions(listOf(transaction))

                // Trigger background sync worker via WorkManager
                scheduleSyncWork(context)
            }
        }
    }

    private fun scheduleSyncWork(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val syncWork = OneTimeWorkRequestBuilder<TransactionSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()

        // Unique work prevents concurrent duplicate sync workers on rapid back-to-back SMS alerts
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_SYNC_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            syncWork
        )
    }

    companion object {
        const val UNIQUE_SYNC_WORK_NAME = "spendwise_sms_sync"
    }
}
