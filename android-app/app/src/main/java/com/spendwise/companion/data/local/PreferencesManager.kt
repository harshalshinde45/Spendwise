package com.spendwise.companion.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.spendwise.companion.data.model.ParsedTransaction
import java.util.UUID

class PreferencesManager(context: Context) {

    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val gson = Gson()

    var authToken: String?
        get() = prefs.getString(KEY_AUTH_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_AUTH_TOKEN, value).apply()

    var userEmail: String?
        get() = prefs.getString(KEY_USER_EMAIL, null)
        set(value) = prefs.edit().putString(KEY_USER_EMAIL, value).apply()

    var userName: String?
        get() = prefs.getString(KEY_USER_NAME, null)
        set(value) = prefs.edit().putString(KEY_USER_NAME, value).apply()

    var backendUrl: String
        get() = prefs.getString(KEY_BACKEND_URL, DEFAULT_BACKEND_URL) ?: DEFAULT_BACKEND_URL
        set(value) = prefs.edit().putString(KEY_BACKEND_URL, value).apply()

    var websiteUrl: String
        get() = prefs.getString(KEY_WEBSITE_URL, DEFAULT_WEBSITE_URL) ?: DEFAULT_WEBSITE_URL
        set(value) = prefs.edit().putString(KEY_WEBSITE_URL, value).apply()

    var deviceId: String
        get() {
            var id = prefs.getString(KEY_DEVICE_ID, null)
            if (id == null) {
                id = UUID.randomUUID().toString()
                prefs.edit().putString(KEY_DEVICE_ID, id).apply()
            }
            return id
        }
        set(value) = prefs.edit().putString(KEY_DEVICE_ID, value).apply()

    var isSmsTrackingEnabled: Boolean
        get() = prefs.getBoolean(KEY_TRACKING_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_TRACKING_ENABLED, value).apply()

    var lastSyncTimestamp: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SYNC, value).apply()

    var totalImportedCount: Int
        get() = prefs.getInt(KEY_TOTAL_IMPORTED, 0)
        set(value) = prefs.edit().putInt(KEY_TOTAL_IMPORTED, value).apply()

    fun isLoggedIn(): Boolean = !authToken.isNullOrBlank()

    fun clearSession() {
        val currentDeviceId = deviceId
        val currentBackend = backendUrl
        val currentWebsite = websiteUrl
        prefs.edit().clear().apply()
        // Retain device id and server/website urls
        deviceId = currentDeviceId
        backendUrl = currentBackend
        websiteUrl = currentWebsite
    }

    // Save recent transactions locally for the UI (capped at 20)
    fun getRecentTransactions(): List<ParsedTransaction> {
        val json = prefs.getString(KEY_RECENT_TXNS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ParsedTransaction>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun addRecentTransaction(transaction: ParsedTransaction) {
        val current = getRecentTransactions().toMutableList()
        // Deduplicate locally by fingerprint
        if (current.none { it.fingerprint == transaction.fingerprint }) {
            current.add(0, transaction)
            val trimmed = current.take(20)
            prefs.edit().putString(KEY_RECENT_TXNS, gson.toJson(trimmed)).apply()
        }
    }

    // Pending offline transactions queue
    fun getPendingTransactions(): List<ParsedTransaction> {
        val json = prefs.getString(KEY_PENDING_TXNS, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<ParsedTransaction>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun enqueuePendingTransactions(transactions: List<ParsedTransaction>) {
        val current = getPendingTransactions().toMutableList()
        for (txn in transactions) {
            if (current.none { it.fingerprint == txn.fingerprint }) {
                current.add(txn)
            }
        }
        prefs.edit().putString(KEY_PENDING_TXNS, gson.toJson(current)).apply()
    }

    fun clearPendingTransactions(syncedFingerprints: Set<String>) {
        val current = getPendingTransactions().filterNot { it.fingerprint in syncedFingerprints }
        prefs.edit().putString(KEY_PENDING_TXNS, gson.toJson(current)).apply()
    }

    companion object {
        private const val PREFS_NAME = "spendwise_companion_prefs"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_BACKEND_URL = "backend_url"
        private const val KEY_WEBSITE_URL = "website_url"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_TRACKING_ENABLED = "tracking_enabled"
        private const val KEY_LAST_SYNC = "last_sync_timestamp"
        private const val KEY_TOTAL_IMPORTED = "total_imported_count"
        private const val KEY_RECENT_TXNS = "recent_txns_json"
        private const val KEY_PENDING_TXNS = "pending_txns_json"

        // Default to local emulator port mapping or production HTTPS endpoint
        const val DEFAULT_BACKEND_URL = "http://10.0.2.2:5001/api"
        const val DEFAULT_WEBSITE_URL = "http://10.0.2.2:5173"
    }
}
