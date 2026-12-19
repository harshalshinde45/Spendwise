package com.spendwise.app.data.remote

import com.google.gson.annotations.SerializedName

// --- Auth DTOs ---
data class RegisterRequest(
    @SerializedName("name") val name: String,
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String,
    @SerializedName("clientType") val clientType: String = "android",
    @SerializedName("deviceId") val deviceId: String? = null
)

data class LoginRequest(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String,
    @SerializedName("clientType") val clientType: String = "android",
    @SerializedName("deviceId") val deviceId: String? = null
)

data class AuthResponse(
    @SerializedName("message") val message: String? = null,
    @SerializedName("token") val token: String,
    @SerializedName("refreshToken") val refreshToken: String? = null,
    @SerializedName("user") val user: UserDto
)

data class UserDto(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("email") val email: String
)

data class RefreshRequest(
    @SerializedName("refreshToken") val refreshToken: String
)

data class LogoutRequest(
    @SerializedName("refreshToken") val refreshToken: String?
)

data class ForgotPasswordRequest(
    @SerializedName("email") val email: String
)

data class ForgotPasswordResponse(
    @SerializedName("status") val status: String? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("devResetCode") val devResetCode: String? = null
)

data class ResetPasswordRequest(
    @SerializedName("email") val email: String,
    @SerializedName("code") val code: String,
    @SerializedName("newPassword") val newPassword: String
)

data class GenericStatusResponse(
    @SerializedName("status") val status: String? = null,
    @SerializedName("message") val message: String? = null
)

// --- Expense & Offline Batch Sync DTOs ---
data class ExpenseDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("clientId") val clientId: String? = null,
    @SerializedName("amountPaise") val amountPaise: Long,
    @SerializedName("category") val category: String,
    @SerializedName("date") val date: String,
    @SerializedName("description") val description: String = "",
    @SerializedName("transactionType") val transactionType: String = "expense",
    @SerializedName("merchant") val merchant: String? = null,
    @SerializedName("paymentMethod") val paymentMethod: String = "OTHER",
    @SerializedName("bank") val bank: String? = null,
    @SerializedName("currency") val currency: String = "INR",
    @SerializedName("source") val source: String = "manual",
    @SerializedName("transactionReference") val transactionReference: String? = null,
    @SerializedName("fingerprint") val fingerprint: String? = null,
    @SerializedName("clientUpdatedAt") val clientUpdatedAt: String? = null,
    @SerializedName("updatedAt") val updatedAt: String? = null
)

data class SyncExpenseUpsertDto(
    @SerializedName("clientId") val clientId: String,
    @SerializedName("serverId") val serverId: String? = null,
    @SerializedName("amountPaise") val amountPaise: Long,
    @SerializedName("category") val category: String,
    @SerializedName("date") val date: String,
    @SerializedName("description") val description: String,
    @SerializedName("transactionType") val transactionType: String,
    @SerializedName("merchant") val merchant: String? = null,
    @SerializedName("paymentMethod") val paymentMethod: String = "OTHER",
    @SerializedName("bank") val bank: String? = null,
    @SerializedName("currency") val currency: String = "INR",
    @SerializedName("source") val source: String = "manual",
    @SerializedName("transactionReference") val transactionReference: String? = null,
    @SerializedName("fingerprint") val fingerprint: String? = null,
    @SerializedName("clientUpdatedAt") val clientUpdatedAt: String
)

data class SyncExpensesRequest(
    @SerializedName("upserts") val upserts: List<SyncExpenseUpsertDto>,
    @SerializedName("deletes") val deletes: List<String>
)

data class SyncConflictDto(
    @SerializedName("clientId") val clientId: String?,
    @SerializedName("serverRecord") val serverRecord: ExpenseDto?,
    @SerializedName("resolution") val resolution: String?
)

data class SyncExpensesResponse(
    @SerializedName("status") val status: String,
    @SerializedName("synced") val synced: List<ExpenseDto> = emptyList(),
    @SerializedName("conflicts") val conflicts: List<SyncConflictDto> = emptyList(),
    @SerializedName("deletedCount") val deletedCount: Int = 0,
    @SerializedName("serverTime") val serverTime: String? = null
)

// --- Budget DTOs ---
data class BudgetPutRequest(
    @SerializedName("amountPaise") val amountPaise: Long,
    @SerializedName("categoryLimits") val categoryLimits: Map<String, Long>? = null
)

data class BudgetDto(
    @SerializedName("month") val month: String,
    @SerializedName("amountPaise") val amountPaise: Long,
    @SerializedName("categoryLimits") val categoryLimits: Map<String, Long>? = null,
    @SerializedName("isSet") val isSet: Boolean = false
)

// --- Gemini AI DTOs ---
data class AiInsightsRequest(
    @SerializedName("month") val month: String
)

data class AiBudgetRecommendationDto(
    @SerializedName("category") val category: String,
    @SerializedName("suggestedLimitINR") val suggestedLimitINR: Double? = null,
    @SerializedName("rationale") val rationale: String
)

data class AiInsightsResponse(
    @SerializedName("status") val status: String? = null,
    @SerializedName("hasData") val hasData: Boolean = false,
    @SerializedName("summary") val summary: String = "",
    @SerializedName("insights") val insights: List<String> = emptyList(),
    @SerializedName("budgetRecommendations") val budgetRecommendations: List<AiBudgetRecommendationDto> = emptyList()
)

data class AiAssistantRequest(
    @SerializedName("question") val question: String,
    @SerializedName("month") val month: String
)

data class AiAssistantResponse(
    @SerializedName("status") val status: String? = null,
    @SerializedName("reply") val reply: String = "",
    @SerializedName("periodUsed") val periodUsed: String? = null,
    @SerializedName("facts") val facts: List<String> = emptyList(),
    @SerializedName("estimates") val estimates: List<String> = emptyList()
)

// --- Savings Goals & Subscriptions Sync DTOs ---
data class GoalDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("clientId") val clientId: String? = null,
    @SerializedName("name") val name: String,
    @SerializedName("targetPaise") val targetPaise: Long,
    @SerializedName("savedPaise") val savedPaise: Long = 0L,
    @SerializedName("targetDate") val targetDate: String = "",
    @SerializedName("personalMessage") val personalMessage: String = "",
    @SerializedName("category") val category: String = "General"
)

data class SyncGoalsRequest(
    @SerializedName("upserts") val upserts: List<GoalDto>,
    @SerializedName("deletes") val deletes: List<String>
)

data class SyncGoalsResponse(
    @SerializedName("status") val status: String = "ok",
    @SerializedName("synced") val synced: List<GoalDto> = emptyList(),
    @SerializedName("deleted") val deleted: List<String> = emptyList()
)

data class SubscriptionDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("clientId") val clientId: String? = null,
    @SerializedName("name") val name: String,
    @SerializedName("merchant") val merchant: String = "",
    @SerializedName("amountPaise") val amountPaise: Long,
    @SerializedName("billingCycle") val billingCycle: String = "MONTHLY",
    @SerializedName("nextDueDate") val nextDueDate: String,
    @SerializedName("category") val category: String = "Entertainment",
    @SerializedName("isActive") val isActive: Boolean = true,
    @SerializedName("autoDetected") val autoDetected: Boolean = false
)

data class SyncSubscriptionsRequest(
    @SerializedName("upserts") val upserts: List<SubscriptionDto>,
    @SerializedName("deletes") val deletes: List<String>
)

data class SyncSubscriptionsResponse(
    @SerializedName("status") val status: String = "ok",
    @SerializedName("synced") val synced: List<SubscriptionDto> = emptyList(),
    @SerializedName("deleted") val deleted: List<String> = emptyList()
)

// --- Session Management, Account Deletion & Privacy Audit DTOs ---
data class SessionItemDto(
    @SerializedName("familyId") val familyId: String,
    @SerializedName("deviceId") val deviceId: String = "device",
    @SerializedName("clientType") val clientType: String = "android",
    @SerializedName("createdAt") val createdAt: String = "",
    @SerializedName("expiresAt") val expiresAt: String = ""
)

data class SessionsListResponse(
    @SerializedName("sessions") val sessions: List<SessionItemDto> = emptyList()
)

data class DeleteAccountRequest(
    @SerializedName("password") val password: String
)

data class AuditEventDto(
    @SerializedName("id") val id: String = "",
    @SerializedName("eventType") val eventType: String = "",
    @SerializedName("clientType") val clientType: String = "",
    @SerializedName("outcome") val outcome: String = "",
    @SerializedName("createdAt") val createdAt: String = ""
)

data class AuditLogResponse(
    @SerializedName("events") val events: List<AuditEventDto> = emptyList()
)
