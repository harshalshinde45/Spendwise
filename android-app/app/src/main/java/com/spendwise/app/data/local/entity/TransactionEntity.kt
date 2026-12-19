package com.spendwise.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

object SyncStatus {
    const val LOCAL_ONLY = "LOCAL_ONLY"
    const val PENDING_SYNC = "PENDING_SYNC"
    const val SYNCED = "SYNCED"
    const val FAILED = "FAILED"
}

object TransactionType {
    const val EXPENSE = "expense"
    const val INCOME = "income"
    const val REFUND = "refund"
    const val CASH_WITHDRAWAL = "cash_withdrawal"
}

/**
 * Primary offline-first Room table for all user financial transactions.
 * clientId acts as the immutable UUID idempotency key across offline edits and backend syncs.
 */
@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["userId", "date"]),
        Index(value = ["userId", "syncStatus"]),
        Index(value = ["userId", "transactionReference"]),
        Index(value = ["userId", "fingerprint"])
    ]
)
data class TransactionEntity(
    @PrimaryKey
    val clientId: String = UUID.randomUUID().toString(),
    val serverId: String? = null,
    val userId: String,
    val amountPaise: Long,
    val type: String = TransactionType.EXPENSE,
    val category: String = "Other",
    val date: String, // YYYY-MM-DD
    val description: String = "",
    val merchant: String? = null,
    val paymentMethod: String = "OTHER",
    val bank: String? = null,
    val currency: String = "INR",
    val source: String = "manual", // manual | sms | notification
    val transactionReference: String? = null,
    val fingerprint: String? = null,
    val syncStatus: String = SyncStatus.PENDING_SYNC,
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
