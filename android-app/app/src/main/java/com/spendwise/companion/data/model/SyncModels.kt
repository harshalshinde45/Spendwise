package com.spendwise.companion.data.model

import com.google.gson.annotations.SerializedName

data class SyncStatusResponse(
    @SerializedName("isDeviceConnected") val isDeviceConnected: Boolean,
    @SerializedName("device") val device: DeviceInfo?,
    @SerializedName("recentImports") val recentImports: List<RecentExpenseDto> = emptyList()
)

data class DeviceInfo(
    @SerializedName("deviceName") val deviceName: String,
    @SerializedName("smsTrackingEnabled") val smsTrackingEnabled: Boolean,
    @SerializedName("lastSyncAt") val lastSyncAt: String?,
    @SerializedName("totalImportedCount") val totalImportedCount: Int
)

data class RecentExpenseDto(
    @SerializedName("id") val id: String,
    @SerializedName("amountPaise") val amountPaise: Long,
    @SerializedName("category") val category: String,
    @SerializedName("date") val date: String,
    @SerializedName("description") val description: String?,
    @SerializedName("merchant") val merchant: String?,
    @SerializedName("paymentMethod") val paymentMethod: String?,
    @SerializedName("source") val source: String?
)

data class UpdateSettingsRequest(
    @SerializedName("smsTrackingEnabled") val smsTrackingEnabled: Boolean? = null,
    @SerializedName("deviceName") val deviceName: String? = null
)
