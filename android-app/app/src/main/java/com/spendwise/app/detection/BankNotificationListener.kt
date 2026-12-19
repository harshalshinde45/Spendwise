package com.spendwise.app.detection

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.spendwise.app.SpendWiseApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Core real-time Notification Listener for SpendWise.
 * Monitors incoming UPI, banking, and SMS app notifications locally on-device.
 * - Ignores SpendWise's own notifications.
 * - Ignores personal chats, OTPs, promotional messages, failed/pending alerts, and collect requests.
 * - Never stores or uploads raw notification text.
 * - Automatically records verified spends into Room and triggers WorkManager cloud sync.
 */
class BankNotificationListener : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val packageName = sbn.packageName ?: return

        // Never process SpendWise's own notifications
        if (packageName == applicationContext.packageName) return

        // Fast-reject unrelated apps before reading notification extras
        val isSupportedApp = TransactionParser.FINANCIAL_APP_PACKAGES.containsKey(packageName) ||
            TransactionParser.SMS_APP_PACKAGES.contains(packageName)
        if (!isSupportedApp) return

        // Ignore ongoing/group summary notifications to prevent duplicate processing
        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val app = applicationContext as? SpendWiseApplication ?: return
        val tokenStore = app.tokenStore
        val userId = tokenStore.userId
        if (!tokenStore.isLoggedIn() || userId.isNullOrBlank()) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank() && bigText.isBlank()) return

        serviceScope.launch {
            runCatching {
                app.financeRepository.processIncomingNotification(
                    userId = userId,
                    packageName = packageName,
                    title = title,
                    text = text,
                    bigText = bigText,
                    postTime = sbn.postTime
                )
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        /**
         * Returns true when the user has granted Android Notification Access to SpendWise.
         */
        fun isNotificationAccessGranted(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false

            val expectedComponent = ComponentName(context, BankNotificationListener::class.java)
            val flatName = expectedComponent.flattenToString()
            val shortFlatName = expectedComponent.flattenToShortString()
            return enabledListeners.split(":").any { entry ->
                entry.equals(flatName, ignoreCase = true) ||
                    entry.equals(shortFlatName, ignoreCase = true) ||
                    entry.contains(context.packageName, ignoreCase = true)
            }
        }
    }
}
