package com.spendwise.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "subscriptions",
    indices = [Index(value = ["userId", "nextDueDate"])]
)
data class SubscriptionEntity(
    @PrimaryKey val clientId: String = UUID.randomUUID().toString(),
    val serverId: String? = null,
    val userId: String,
    val name: String,
    val merchant: String,
    val amountPaise: Long,
    val billingCycle: String = "MONTHLY", // MONTHLY | YEARLY | WEEKLY
    val nextDueDate: String, // YYYY-MM-DD
    val category: String = "Entertainment",
    val isActive: Boolean = true,
    val autoDetected: Boolean = false,
    val syncStatus: String = SyncStatus.PENDING_SYNC,
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
