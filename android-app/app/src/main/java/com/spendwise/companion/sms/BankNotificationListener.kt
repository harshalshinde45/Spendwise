package com.spendwise.companion.sms

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.spendwise.companion.data.local.PreferencesManager
import com.spendwise.companion.sync.TransactionSyncWorker
import java.util.concurrent.TimeUnit

/**
 * Play Store-friendly alternative to RECEIVE_SMS:
 * Listens strictly to whitelisted Indian UPI & Banking app notifications when explicitly enabled
 * by the user in Android Notification Access settings.
 * Never reads chat apps, never stores raw notification text, and reuses TransactionParser.
 */
class BankNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val packageName = sbn?.packageName ?: return
        val providerCode = WHITELISTED_FINANCIAL_PACKAGES[packageName] ?: return

        val prefs = PreferencesManager(applicationContext)
        if (!prefs.isLoggedIn() || !prefs.isSmsTrackingEnabled) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()

        val combinedBody = listOf(title, bigText.ifBlank { text })
            .filter { it.isNotBlank() }
            .joinToString(" ")

        if (combinedBody.isBlank()) return

        val transaction = TransactionParser.parse(
            sender = providerCode,
            body = combinedBody,
            smsReceivedTimestampMs = sbn.postTime
        )

        if (transaction != null) {
            prefs.addRecentTransaction(transaction)
            prefs.enqueuePendingTransactions(listOf(transaction))

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val syncWork = OneTimeWorkRequestBuilder<TransactionSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                SmsReceiver.UNIQUE_SYNC_WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                syncWork
            )
        }
    }

    companion object {
        // Strictly whitelisted financial & UPI packages (chat/personal apps are never inspected)
        private val WHITELISTED_FINANCIAL_PACKAGES = mapOf(
            "com.google.android.apps.nbu.paisa.user" to "VM-GPAY",
            "com.phonepe.app" to "VM-PHONEPE",
            "net.one97.paytm" to "VM-PAYTM",
            "com.snapwork.hdfc" to "VM-HDFCBK",
            "com.csam.icici.bank.imobile" to "AX-ICICIB",
            "com.sbi.lotusintouch" to "AD-SBIINB",
            "com.axis.mobile" to "AX-AXISBK",
            "in.org.npci.upiapp" to "VM-BHIM"
        )
    }
}
