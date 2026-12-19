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
    val onboardingCompleted: Boolean = false,
    val profileSetupCompleted: Boolean = false,
    val monthlyIncomeTargetPaise: Long = 0L,
    val smsDetectionEnabled: Boolean = false,
    val notificationDetectionEnabled: Boolean = true,
    val autoRecordDetectedSpends: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val dailySummaryEnabled: Boolean = true,
    val hideNotificationAmounts: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val screenSecurityEnabled: Boolean = true,
    val aiCloudEnabled: Boolean = true,
    val budgetAlertThresholds: List<Int> = listOf(50, 75, 90, 100),
    val lastSyncTimestamp: Long = 0L,
    val lastSyncServerCursor: String = "",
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
            onboardingCompleted = prefs[KEY_ONBOARDING_DONE] ?: false,
            profileSetupCompleted = prefs[KEY_PROFILE_SETUP_DONE] ?: false,
            monthlyIncomeTargetPaise = prefs[KEY_MONTHLY_INCOME_TARGET] ?: 0L,
            smsDetectionEnabled = prefs[KEY_SMS_ENABLED] ?: false,
            notificationDetectionEnabled = prefs[KEY_NOTIF_DETECTION_ENABLED] ?: true,
            autoRecordDetectedSpends = prefs[KEY_AUTO_RECORD_SPENDS] ?: true,
            notificationsEnabled = prefs[KEY_NOTIFICATIONS_ENABLED] ?: true,
            dailySummaryEnabled = prefs[KEY_DAILY_SUMMARY_ENABLED] ?: true,
            hideNotificationAmounts = prefs[KEY_HIDE_NOTIF_AMOUNTS] ?: true,
            biometricLockEnabled = prefs[KEY_BIOMETRIC_LOCK] ?: false,
            screenSecurityEnabled = prefs[KEY_SCREEN_SECURITY] ?: true,
            aiCloudEnabled = prefs[KEY_AI_CLOUD_ENABLED] ?: true,
            budgetAlertThresholds = parsedThresholds,
            lastSyncTimestamp = prefs[KEY_LAST_SYNC] ?: 0L,
            lastSyncServerCursor = prefs[KEY_LAST_SYNC_CURSOR] ?: "",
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

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.dataStore.edit { it[KEY_ONBOARDING_DONE] = done }
    }

    suspend fun setProfileSetupCompleted(done: Boolean) {
        context.dataStore.edit { it[KEY_PROFILE_SETUP_DONE] = done }
    }

    suspend fun setMonthlyIncomeTargetPaise(paise: Long) {
        context.dataStore.edit { it[KEY_MONTHLY_INCOME_TARGET] = paise.coerceAtLeast(0L) }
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

    suspend fun setHideNotificationAmounts(hidden: Boolean) {
        context.dataStore.edit { it[KEY_HIDE_NOTIF_AMOUNTS] = hidden }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setScreenSecurityEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_SCREEN_SECURITY] = enabled }
    }

    suspend fun setAiCloudEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AI_CLOUD_ENABLED] = enabled }
    }

    suspend fun setBudgetAlertThresholds(thresholds: List<Int>) {
        val clean = thresholds.filter { it in 10..150 }.distinct().sorted().joinToString(",")
        context.dataStore.edit { it[KEY_ALERT_THRESHOLDS] = clean.ifBlank { "50,75,90,100" } }
    }

    suspend fun setLastSyncTimestamp(timestamp: Long) {
        context.dataStore.edit { it[KEY_LAST_SYNC] = timestamp }
    }

    suspend fun setLastSyncServerCursor(cursor: String) {
        context.dataStore.edit { it[KEY_LAST_SYNC_CURSOR] = cursor }
    }

    suspend fun setLastAlertedThresholdsJson(json: String) {
        context.dataStore.edit { it[KEY_LAST_ALERTED] = json }
    }

    suspend fun clearAllUserPreferences() {
        context.dataStore.edit { it.clear() }
    }

    companion object {
        const val DEFAULT_BACKEND_URL = "https://spendwise-uope.onrender.com/api"

        private val KEY_BACKEND_URL = stringPreferencesKey("backend_url")
        private val KEY_CURRENCY = stringPreferencesKey("currency_code")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        private val KEY_PROFILE_SETUP_DONE = booleanPreferencesKey("profile_setup_completed")
        private val KEY_MONTHLY_INCOME_TARGET = longPreferencesKey("monthly_income_target_paise")
        private val KEY_SMS_ENABLED = booleanPreferencesKey("sms_detection_enabled")
        private val KEY_NOTIF_DETECTION_ENABLED = booleanPreferencesKey("notification_detection_enabled")
        private val KEY_AUTO_RECORD_SPENDS = booleanPreferencesKey("auto_record_detected_spends")
        private val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        private val KEY_DAILY_SUMMARY_ENABLED = booleanPreferencesKey("daily_summary_enabled")
        private val KEY_HIDE_NOTIF_AMOUNTS = booleanPreferencesKey("hide_notification_amounts")
        private val KEY_BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        private val KEY_SCREEN_SECURITY = booleanPreferencesKey("screen_security_enabled")
        private val KEY_AI_CLOUD_ENABLED = booleanPreferencesKey("ai_cloud_enabled")
        private val KEY_ALERT_THRESHOLDS = stringPreferencesKey("budget_alert_thresholds")
        private val KEY_LAST_SYNC = longPreferencesKey("last_sync_timestamp")
        private val KEY_LAST_SYNC_CURSOR = stringPreferencesKey("last_sync_server_cursor")
        private val KEY_LAST_ALERTED = stringPreferencesKey("last_alerted_thresholds_json")
    }
}
