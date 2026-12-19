package com.spendwise.app.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.SecureRandom

/**
 * Android Keystore-backed key manager for SQLCipher AES-256 database encryption.
 * Never hardcodes passphrases and never falls back to plaintext SharedPreferences.
 */
object DatabaseKeyManager {

    private const val KEY_PREFS_NAME = "spendwise_db_keystore_vault"
    private const val KEY_DB_PASSPHRASE = "sqlcipher_passphrase_v1"
    private const val KEY_BYTES_LENGTH = 32 // 256-bit random key

    @Synchronized
    fun getOrCreatePassphrase(context: Context): ByteArray {
        val prefs = createEncryptedPrefs(context.applicationContext)
        val existingB64 = prefs.getString(KEY_DB_PASSPHRASE, null)
        if (!existingB64.isNullOrBlank()) {
            val decoded = runCatching { Base64.decode(existingB64, Base64.NO_WRAP) }.getOrNull()
            if (decoded != null && decoded.size == KEY_BYTES_LENGTH) {
                return decoded
            }
        }

        val freshKey = generateRandomKeyBytes()
        prefs.edit()
            .putString(KEY_DB_PASSPHRASE, Base64.encodeToString(freshKey, Base64.NO_WRAP))
            .commit()
        return freshKey
    }

    fun generateRandomKeyBytes(length: Int = KEY_BYTES_LENGTH): ByteArray {
        val bytes = ByteArray(length)
        SecureRandom().nextBytes(bytes)
        return bytes
    }

    @Synchronized
    fun wipeKey(context: Context) {
        runCatching {
            val prefs = createEncryptedPrefs(context.applicationContext)
            prefs.edit().clear().commit()
        }
        context.applicationContext.deleteSharedPreferences(KEY_PREFS_NAME)
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            buildEncryptedPrefs(context)
        } catch (_: Exception) {
            // If Keystore entry was invalidated (e.g. OS backup restore), reset the vault rather than
            // ever downgrading to plaintext storage.
            context.deleteSharedPreferences(KEY_PREFS_NAME)
            buildEncryptedPrefs(context)
        }
    }

    private fun buildEncryptedPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            KEY_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
}
