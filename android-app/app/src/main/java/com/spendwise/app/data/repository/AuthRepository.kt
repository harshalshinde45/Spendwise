package com.spendwise.app.data.repository

import android.content.Context
import androidx.work.WorkManager
import com.spendwise.app.data.preferences.SecureTokenStore
import com.spendwise.app.data.preferences.UserPreferencesRepository
import com.spendwise.app.data.remote.ForgotPasswordRequest
import com.spendwise.app.data.remote.LoginRequest
import com.spendwise.app.data.remote.LogoutRequest
import com.spendwise.app.data.remote.RegisterRequest
import com.spendwise.app.data.remote.ResetPasswordRequest
import com.spendwise.app.data.remote.RetrofitClient
import org.json.JSONObject

sealed class AuthResult<out T> {
    data class Success<T>(val data: T) : AuthResult<T>()
    data class Error(val message: String) : AuthResult<Nothing>()
}

class AuthRepository(
    private val context: Context,
    private val tokenStore: SecureTokenStore,
    private val prefsRepo: UserPreferencesRepository
) {
    fun isLoggedIn(): Boolean = tokenStore.isLoggedIn()
    fun currentUserId(): String? = tokenStore.userId
    fun currentUserName(): String? = tokenStore.userName
    fun currentUserEmail(): String? = tokenStore.userEmail

    suspend fun login(email: String, password: String): AuthResult<Unit> {
        return try {
            val baseUrl = prefsRepo.getSettingsOnce().backendUrl
            val api = RetrofitClient.createUnauthenticatedApi(baseUrl)
            val response = api.login(
                LoginRequest(
                    email = email.trim(),
                    password = password,
                    clientType = "android",
                    deviceId = tokenStore.deviceId
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                tokenStore.saveSession(
                    accessToken = body.token,
                    refreshToken = body.refreshToken,
                    userId = body.user.id,
                    name = body.user.name,
                    email = body.user.email
                )
                AuthResult.Success(Unit)
            } else {
                AuthResult.Error(parseErrorMessage(response.errorBody()?.string(), "Invalid email or password."))
            }
        } catch (e: Exception) {
            AuthResult.Error(e.localizedMessage ?: "Network unavailable. Please check your connection.")
        }
    }

    suspend fun register(name: String, email: String, password: String): AuthResult<Unit> {
        return try {
            val baseUrl = prefsRepo.getSettingsOnce().backendUrl
            val api = RetrofitClient.createUnauthenticatedApi(baseUrl)
            val response = api.register(
                RegisterRequest(
                    name = name.trim(),
                    email = email.trim(),
                    password = password,
                    clientType = "android",
                    deviceId = tokenStore.deviceId
                )
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                tokenStore.saveSession(
                    accessToken = body.token,
                    refreshToken = body.refreshToken,
                    userId = body.user.id,
                    name = body.user.name,
                    email = body.user.email
                )
                AuthResult.Success(Unit)
            } else {
                AuthResult.Error(parseErrorMessage(response.errorBody()?.string(), "Registration failed."))
            }
        } catch (e: Exception) {
            AuthResult.Error(e.localizedMessage ?: "Network unavailable.")
        }
    }

    suspend fun forgotPassword(email: String): AuthResult<Pair<String, String?>> {
        return try {
            val baseUrl = prefsRepo.getSettingsOnce().backendUrl
            val api = RetrofitClient.createUnauthenticatedApi(baseUrl)
            val response = api.forgotPassword(ForgotPasswordRequest(email.trim()))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                AuthResult.Success((body.message ?: "Reset instructions prepared.") to body.devResetCode)
            } else {
                AuthResult.Error(parseErrorMessage(response.errorBody()?.string(), "Unable to request password reset."))
            }
        } catch (e: Exception) {
            AuthResult.Error(e.localizedMessage ?: "Network unavailable.")
        }
    }

    suspend fun resetPassword(email: String, code: String, newPassword: String): AuthResult<String> {
        return try {
            val baseUrl = prefsRepo.getSettingsOnce().backendUrl
            val api = RetrofitClient.createUnauthenticatedApi(baseUrl)
            val response = api.resetPassword(
                ResetPasswordRequest(email = email.trim(), code = code.trim(), newPassword = newPassword)
            )
            val body = response.body()
            if (response.isSuccessful && body != null) {
                AuthResult.Success(body.message ?: "Password updated. You can now sign in.")
            } else {
                AuthResult.Error(parseErrorMessage(response.errorBody()?.string(), "Invalid or expired reset code."))
            }
        } catch (e: Exception) {
            AuthResult.Error(e.localizedMessage ?: "Network unavailable.")
        }
    }

    suspend fun logout() {
        try {
            val baseUrl = prefsRepo.getSettingsOnce().backendUrl
            val api = RetrofitClient.createUnauthenticatedApi(baseUrl)
            api.logout(LogoutRequest(tokenStore.refreshToken))
        } catch (_: Exception) {
            // Best-effort remote revoke; local wipe always runs
        } finally {
            WorkManager.getInstance(context.applicationContext).cancelAllWork()
            tokenStore.clearSession()
        }
    }

    private fun parseErrorMessage(rawJson: String?, fallback: String): String {
        if (rawJson.isNullOrBlank()) return fallback
        return try {
            val obj = JSONObject(rawJson)
            obj.optString("message").ifBlank { fallback }
        } catch (_: Exception) {
            fallback
        }
    }
}
