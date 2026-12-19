package com.spendwise.app.detection

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.spendwise.app.data.local.SpendWiseDatabase
import com.spendwise.app.data.local.entity.PendingDetectionEntity
import com.spendwise.app.data.preferences.SecureTokenStore
import com.spendwise.app.data.preferences.UserPreferencesRepository
import com.spendwise.app.domain.intelligence.FinancialIntelligenceEngine
import com.spendwise.app.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Privacy-first opt-in SMS BroadcastReceiver.
 * Processes eligible bank/UPI SMS messages strictly on-device and stages structured details
 * into Room's PendingDetectionEntity so the user can review, edit, confirm, or reject them.
 * Raw SMS text is NEVER stored or transmitted.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val tokenStore = SecureTokenStore(context)
        val userId = tokenStore.userId
        if (!tokenStore.isLoggedIn() || userId.isNullOrBlank()) return

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val grouped = messages.groupBy { it.originatingAddress.orEmpty() }
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefsRepo = UserPreferencesRepository(context)
                val settings = prefsRepo.getSettingsOnce()
                if (!settings.smsDetectionEnabled) return@launch

                val db = SpendWiseDatabase.getInstance(context)

                for ((sender, parts) in grouped) {
                    if (sender.isBlank()) continue
                    val fullBody = parts.joinToString("") { it.messageBody.orEmpty() }
                    val timestamp = parts.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()

                    val extracted = TransactionParser.parse(sender, fullBody, timestamp) ?: continue

                    // Avoid staging exact duplicate pending detection
                    if (db.pendingDetectionDao().countByFingerprint(userId, extracted.fingerprint) > 0) {
                        continue
                    }

                    val existingDupCount = db.transactionDao().countPotentialDuplicates(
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
                            detectionSource = "sms",
                            possibleDuplicate = existingDupCount > 0,
                            detectedAt = timestamp
                        )
                    )

                    if (settings.notificationsEnabled) {
                        NotificationHelper.notify(
                            context = context,
                            channelId = NotificationHelper.CHANNEL_SYNC_STATUS,
                            notificationId = extracted.fingerprint.hashCode(),
                            title = "Transaction Detected (${extracted.merchant})",
                            body = "${FinancialIntelligenceEngine.formatMoney(extracted.amountPaise, settings.currencyCode)} via ${extracted.paymentMethod}. Open SpendWise to review and confirm."
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
