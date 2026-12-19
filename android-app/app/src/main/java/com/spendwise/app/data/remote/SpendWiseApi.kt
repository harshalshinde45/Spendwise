package com.spendwise.app.data.remote

import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.HTTP
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface SpendWiseApi {

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<AuthResponse>

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("auth/refresh")
    fun refreshSync(@Body request: RefreshRequest): Call<AuthResponse>

    @POST("auth/logout")
    suspend fun logout(@Body request: LogoutRequest): Response<GenericStatusResponse>

    @POST("auth/logout-all")
    suspend fun logoutAllSessions(): Response<GenericStatusResponse>

    @GET("auth/sessions")
    suspend fun listSessions(): Response<SessionsListResponse>

    @DELETE("auth/sessions/{familyId}")
    suspend fun revokeSession(@Path("familyId") familyId: String): Response<GenericStatusResponse>

    @HTTP(method = "DELETE", path = "auth/account", hasBody = true)
    suspend fun deleteAccount(@Body request: DeleteAccountRequest): Response<GenericStatusResponse>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(@Body request: ForgotPasswordRequest): Response<ForgotPasswordResponse>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<GenericStatusResponse>

    @GET("expenses")
    suspend fun getExpenses(@Query("month") month: String? = null): Response<List<ExpenseDto>>

    @POST("expenses/sync")
    suspend fun syncExpenses(@Body request: SyncExpensesRequest): Response<SyncExpensesResponse>

    @GET("budgets/{month}")
    suspend fun getBudget(@Path("month") month: String): Response<BudgetDto>

    @PUT("budgets/{month}")
    suspend fun saveBudget(
        @Path("month") month: String,
        @Body request: BudgetPutRequest
    ): Response<BudgetDto>

    @GET("goals")
    suspend fun getGoals(): Response<List<GoalDto>>

    @POST("goals/sync")
    suspend fun syncGoals(@Body request: SyncGoalsRequest): Response<SyncGoalsResponse>

    @GET("subscriptions")
    suspend fun getSubscriptions(): Response<List<SubscriptionDto>>

    @POST("subscriptions/sync")
    suspend fun syncSubscriptions(@Body request: SyncSubscriptionsRequest): Response<SyncSubscriptionsResponse>

    @GET("privacy/export")
    suspend fun exportPrivacyData(): Response<ResponseBody>

    @GET("privacy/audit-log")
    suspend fun getAuditLog(): Response<AuditLogResponse>

    @POST("ai/insights")
    suspend fun getAiInsights(@Body request: AiInsightsRequest): Response<AiInsightsResponse>

    @POST("ai/assistant")
    suspend fun askAiAssistant(@Body request: AiAssistantRequest): Response<AiAssistantResponse>
}
