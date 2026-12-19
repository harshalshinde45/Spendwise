package com.spendwise.app.data.remote

import com.spendwise.app.data.preferences.SecureTokenStore
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Transparently rotates expired access JWTs using POST /api/auth/refresh on 401 responses.
 */
class TokenAuthenticator(
    private val tokenStore: SecureTokenStore,
    private val baseUrlProvider: () -> String
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 2) {
            return null
        }

        // Do not attempt refresh on auth endpoints themselves
        val path = response.request.url.encodedPath
        if (path.contains("/auth/login") || path.contains("/auth/register") || path.contains("/auth/refresh")) {
            return null
        }

        synchronized(lock) {
            val currentAccess = tokenStore.accessToken
            val reqAuth = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()
            if (!currentAccess.isNullOrBlank() && currentAccess != reqAuth) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $currentAccess")
                    .build()
            }

            val refreshToken = tokenStore.refreshToken ?: return null
            return try {
                val refreshApi = RetrofitClient.createUnauthenticatedApi(baseUrlProvider())
                val refreshCall = refreshApi.refreshSync(RefreshRequest(refreshToken)).execute()
                val body = refreshCall.body()
                if (refreshCall.isSuccessful && body != null) {
                    tokenStore.updateTokens(body.token, body.refreshToken)
                    response.request.newBuilder()
                        .header("Authorization", "Bearer ${body.token}")
                        .build()
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}

object RetrofitClient {

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().removeSuffix("/")
        val withApi = if (trimmed.endsWith("/api")) trimmed else "$trimmed/api"
        return "$withApi/"
    }

    fun createUnauthenticatedApi(rawBaseUrl: String): SpendWiseApi {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(normalizeBaseUrl(rawBaseUrl))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SpendWiseApi::class.java)
    }

    fun createAuthenticatedApi(
        rawBaseUrl: String,
        tokenStore: SecureTokenStore
    ): SpendWiseApi {
        val authInterceptor = Interceptor { chain ->
            val original = chain.request()
            val token = tokenStore.accessToken
            val req = if (!token.isNullOrBlank() && original.header("Authorization") == null) {
                original.newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build()
            } else {
                original
            }
            chain.proceed(req)
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .authenticator(TokenAuthenticator(tokenStore) { rawBaseUrl })
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(normalizeBaseUrl(rawBaseUrl))
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SpendWiseApi::class.java)
    }
}
