package com.spendwise.companion.data.api

import com.spendwise.companion.data.model.ImportRequest
import com.spendwise.companion.data.model.ImportResponse
import com.spendwise.companion.data.model.LoginRequest
import com.spendwise.companion.data.model.LoginResponse
import com.spendwise.companion.data.model.SyncStatusResponse
import com.spendwise.companion.data.model.UpdateSettingsRequest
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT

interface SpendWiseApi {

    @POST("auth/login")
    suspend fun login(
        @Body request: LoginRequest
    ): Response<LoginResponse>

    @POST("mobile/transactions/import")
    suspend fun importTransactions(
        @Header("Authorization") token: String,
        @Body request: ImportRequest
    ): Response<ImportResponse>

    @GET("mobile/sync/status")
    suspend fun getSyncStatus(
        @Header("Authorization") token: String
    ): Response<SyncStatusResponse>

    @PUT("mobile/settings")
    suspend fun updateSettings(
        @Header("Authorization") token: String,
        @Body request: UpdateSettingsRequest
    ): Response<Map<String, Any>>

    @DELETE("mobile/disconnect")
    suspend fun disconnectDevice(
        @Header("Authorization") token: String
    ): Response<Map<String, Any>>
}
