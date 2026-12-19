package com.spendwise.app.detection

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.spendwise.app.data.local.SpendWiseDatabase
import com.spendwise.app.data.local.entity.PendingDetectionEntity
import com.spendwise.app.data.preferences.SecureTokenStore
import com.spendwise.app.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Google Play-friendly optional alternative to RECEIVE_SMS.
 * Inspects ONLY whitelisted Indian banking & UPI app notifications when explicitly enabled
 * by the user in Android Notification Access settings. Stages structured entries for user review.
 */
class BankNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val packageName = sbn?.packageName ?: return
        val providerCode = WHITELISTED_FINANCIAL_PACKAGES[packageName] ?: return

        val tokenStore = SecureTokenStore(applicationContext)
        val userId = tokenStore.userId
        if (!tokenStore.isLoggedIn() || userId.isNullOrBlank()) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val combinedBody = listOf(title, bigText.ifBlank { text })
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (combinedBody.isBlank()) return

        CoroutineScope(Dispatchers.IO).launch {
            val prefsRepo = UserPreferencesRepository(applicationContext)
            val settings = prefsRepo.getSettingsOnce()
            if (!settings.notificationDetectionEnabled) return@launch

            val extracted = TransactionParser.parse(providerCode, combinedBody, sbn.postTime) ?: return@launch
            val db = SpendWiseDatabase.getInstance(applicationContext)

            if (db.pendingDetectionDao().countByFingerprint(userId, extracted.fingerprint) > 0) return@launch

            val dupCount = db.transactionDao().countPotentialDuplicates(
                userId = userId,
                reference = extracted.transactionReference,
                fingerprint = extracted.fingerprint
            )

            db.pendingDetectionDao().insert(
                PendingDetectionEntity(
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
                    possibleDuplicate = dupCount > 0,
                    detectedAt = sbn.postTime
                )
            )
        }
    }

    companion object {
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
