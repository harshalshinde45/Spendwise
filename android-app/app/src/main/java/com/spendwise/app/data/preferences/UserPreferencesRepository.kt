package com.spendwise.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "spendwise_settings")

data class UserSettings(
    val backendUrl: String = UserPreferencesRepository.DEFAULT_BACKEND_URL,
    val currencyCode: String = "INR",
    val themeMode: String = "SYSTEM", // SYSTEM | LIGHT | DARK
    val smsDetectionEnabled: Boolean = false,
    val notificationDetectionEnabled: Boolean = true,
    val autoRecordDetectedSpends: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val dailySummaryEnabled: Boolean = true,
    val budgetAlertThresholds: List<Int> = listOf(50, 75, 90, 100),
    val lastSyncTimestamp: Long = 0L,
    val lastAlertedThresholdsJson: String = "{}"
)

class UserPreferencesRepository(private val context: Context) {

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val rawThresholds = prefs[KEY_ALERT_THRESHOLDS] ?: "50,75,90,100"
        val parsedThresholds = rawThresholds.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 10..150 }
            .sorted()
            .ifEmpty { listOf(50, 75, 90, 100) }

        UserSettings(
            backendUrl = prefs[KEY_BACKEND_URL] ?: DEFAULT_BACKEND_URL,
            currencyCode = prefs[KEY_CURRENCY] ?: "INR",
            themeMode = prefs[KEY_THEME_MODE] ?: "SYSTEM",
            smsDetectionEnabled = prefs[KEY_SMS_ENABLED] ?: false,
            notificationDetectionEnabled = prefs[KEY_NOTIF_DETECTION_ENABLED] ?: true,
            autoRecordDetectedSpends = prefs[KEY_AUTO_RECORD_SPENDS] ?: true,
            notificationsEnabled = prefs[KEY_NOTIFICATIONS_ENABLED] ?: true,
            dailySummaryEnabled = prefs[KEY_DAILY_SUMMARY_ENABLED] ?: true,
            budgetAlertThresholds = parsedThresholds,
            lastSyncTimestamp = prefs[KEY_LAST_SYNC] ?: 0L,
            lastAlertedThresholdsJson = prefs[KEY_LAST_ALERTED] ?: "{}"
        )
    }

    suspend fun getSettingsOnce(): UserSettings = settingsFlow.first()

    suspend fun setBackendUrl(url: String) {
        val normalized = url.trim().removeSuffix("/")
        context.dataStore.edit { it[KEY_BACKEND_URL] = normalized.ifBlank { DEFAULT_BACKEND_URL } }
    }

    suspend fun setCurrencyCode(code: String) {
        context.dataStore.edit { it[KEY_CURRENCY] = code.uppercase() }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    suspend fun setSmsDetectionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_SMS_ENABLED] = enabled }
    }

    suspend fun setNotificationDetectionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_NOTIF_DETECTION_ENABLED] = enabled }
    }

    suspend fun setAutoRecordDetectedSpends(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_RECORD_SPENDS] = enabled }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setDailySummaryEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DAILY_SUMMARY_ENABLED] = enabled }
    }

    suspend fun setBudgetAlertThresholds(thresholds: List<Int>) {
        val clean = thresholds.filter { it in 10..150 }.distinct().sorted().joinToString(",")
        context.dataStore.edit { it[KEY_ALERT_THRESHOLDS] = clean.ifBlank { "50,75,90,100" } }
    }

    suspend fun setLastSyncTimestamp(timestamp: Long) {
        context.dataStore.edit { it[KEY_LAST_SYNC] = timestamp }
    }

    suspend fun setLastAlertedThresholdsJson(json: String) {
        context.dataStore.edit { it[KEY_LAST_ALERTED] = json }
    }

    companion object {
        const val DEFAULT_BACKEND_URL = "https://spendwise-uope.onrender.com/api"

        private val KEY_BACKEND_URL = stringPreferencesKey("backend_url")
        private val KEY_CURRENCY = stringPreferencesKey("currency_code")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_SMS_ENABLED = booleanPreferencesKey("sms_detection_enabled")
        private val KEY_NOTIF_DETECTION_ENABLED = booleanPreferencesKey("notification_detection_enabled")
        private val KEY_AUTO_RECORD_SPENDS = booleanPreferencesKey("auto_record_detected_spends")
        private val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        private val KEY_DAILY_SUMMARY_ENABLED = booleanPreferencesKey("daily_summary_enabled")
        private val KEY_ALERT_THRESHOLDS = stringPreferencesKey("budget_alert_thresholds")
        private val KEY_LAST_SYNC = longPreferencesKey("last_sync_timestamp")
        private val KEY_LAST_ALERTED = stringPreferencesKey("last_alerted_thresholds_json")
    }
}
