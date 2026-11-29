package com.spendwise.companion.data.model

import com.google.gson.annotations.SerializedName

/**
 * Structured financial details extracted from SMS on-device.
 * Raw SMS text is NEVER stored in this model or sent to backend.
 */
data class ParsedTransaction(
    @SerializedName("amountPaise") val amountPaise: Long,
    @SerializedName("type") val type: String = "expense",
    @SerializedName("category") val category: String = "Other",
    @SerializedName("merchant") val merchant: String,
    @SerializedName("paymentMethod") val paymentMethod: String = "OTHER",
    @SerializedName("bank") val bank: String? = null,
    @SerializedName("currency") val currency: String = "INR",
    @SerializedName("transactionReference") val transactionReference: String? = null,
    @SerializedName("fingerprint") val fingerprint: String,
    @SerializedName("rawSender") val rawSender: String,
    @SerializedName("date") val date: String, // YYYY-MM-DD
    @SerializedName("timestamp") val timestamp: String // ISO 8601
)

data class ImportRequest(
    @SerializedName("deviceId") val deviceId: String,
    @SerializedName("deviceName") val deviceName: String? = null,
    @SerializedName("transactions") val transactions: List<ParsedTransaction>
)

data class ImportResponse(
    @SerializedName("status") val status: String,
    @SerializedName("imported") val imported: Int,
    @SerializedName("duplicatesSkipped") val duplicatesSkipped: Int,
    @SerializedName("failed") val failed: Int = 0,
    @SerializedName("importedIds") val importedIds: List<String> = emptyList()
)
