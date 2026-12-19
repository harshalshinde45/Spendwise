package com.spendwise.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

object DetectionStatus {
    const val PENDING = "PENDING"
    const val CONFIRMED = "CONFIRMED"
    const val REJECTED = "REJECTED"
}

/**
 * Staging table for auto-detected SMS/Notification financial alerts.
 * Raw SMS or notification body is NEVER stored here—only structured extracted fields.
 * Users explicitly confirm, edit, or reject entries before they enter the main ledger.
 */
@Entity(
    tableName = "pending_detections",
    indices = [
        Index(value = ["userId", "status"]),
        Index(value = ["userId", "fingerprint"])
    ]
)
data class PendingDetectionEntity(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val amountPaise: Long,
    val type: String = TransactionType.EXPENSE,
    val category: String = "Other",
    val merchant: String,
    val paymentMethod: String = "UPI",
    val bank: String? = null,
    val currency: String = "INR",
    val date: String, // YYYY-MM-DD
    val transactionReference: String? = null,
    val fingerprint: String,
    val rawSender: String,
    val detectionSource: String = "sms", // sms | notification
    val possibleDuplicate: Boolean = false,
    val confidenceScore: Double = 0.9,
    val status: String = DetectionStatus.PENDING,
    val detectedAt: Long = System.currentTimeMillis()
)
