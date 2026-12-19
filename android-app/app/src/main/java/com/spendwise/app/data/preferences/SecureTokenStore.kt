package com.spendwise.app.data.preferences

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID

/**
 * Hardware-backed AES-256 encrypted storage strictly for authentication secrets and user identity.
 * Fail-closed: NEVER falls back to unencrypted SharedPreferences.
 */
class SecureTokenStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = createFailClosedEncryptedPrefs(appContext)

    private fun createFailClosedEncryptedPrefs(ctx: Context): SharedPreferences {
        return try {
            buildEncryptedPrefs(ctx)
        } catch (_: Exception) {
            // Corrupted Keystore entry -> wipe stale token file and re-initialize encrypted vault
            ctx.deleteSharedPreferences(SECURE_PREFS_NAME)
            buildEncryptedPrefs(ctx)
        }
    }

    private fun buildEncryptedPrefs(ctx: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(ctx)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            ctx,
            SECURE_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    var accessToken: String?
        get() = prefs.getString(KEY_ACCESS_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_ACCESS_TOKEN, value).apply()

    var refreshToken: String?
        get() = prefs.getString(KEY_REFRESH_TOKEN, null)
        set(value) = prefs.edit().putString(KEY_REFRESH_TOKEN, value).apply()

    var userId: String?
        get() = prefs.getString(KEY_USER_ID, null)
        set(value) = prefs.edit().putString(KEY_USER_ID, value).apply()

    var userName: String?
        get() = prefs.getString(KEY_USER_NAME, null)
        set(value) = prefs.edit().putString(KEY_USER_NAME, value).apply()

    var userEmail: String?
        get() = prefs.getString(KEY_USER_EMAIL, null)
        set(value) = prefs.edit().putString(KEY_USER_EMAIL, value).apply()

    val deviceId: String
        get() {
            var id = prefs.getString(KEY_DEVICE_ID, null)
            if (id.isNullOrBlank()) {
                id = UUID.randomUUID().toString()
                prefs.edit().putString(KEY_DEVICE_ID, id).apply()
            }
            return id
        }

    fun isLoggedIn(): Boolean = !accessToken.isNullOrBlank() && !userId.isNullOrBlank()

    fun saveSession(
        accessToken: String,
        refreshToken: String?,
        userId: String,
        name: String,
        email: String
    ) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putString(KEY_USER_ID, userId)
            .putString(KEY_USER_NAME, name)
            .putString(KEY_USER_EMAIL, email)
            .apply()
    }

    fun updateTokens(accessToken: String, refreshToken: String?) {
        prefs.edit()
            .putString(KEY_ACCESS_TOKEN, accessToken)
            .apply {
                if (!refreshToken.isNullOrBlank()) {
                    putString(KEY_REFRESH_TOKEN, refreshToken)
                }
            }
            .apply()
    }

    fun clearSession() {
        val preservedDeviceId = deviceId
        prefs.edit().clear().putString(KEY_DEVICE_ID, preservedDeviceId).apply()
    }

    fun wipeAll() {
        prefs.edit().clear().commit()
        appContext.deleteSharedPreferences(SECURE_PREFS_NAME)
    }

    companion object {
        private const val SECURE_PREFS_NAME = "spendwise_secure_tokens"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_DEVICE_ID = "device_id"
    }
}
