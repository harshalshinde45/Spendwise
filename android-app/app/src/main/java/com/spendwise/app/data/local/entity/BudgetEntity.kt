package com.spendwise.app.data.local.entity

import androidx.room.Entity

/**
 * Offline-first monthly budget & category-specific limits stored per user and month (YYYY-MM).
 */
@Entity(
    tableName = "budgets",
    primaryKeys = ["userId", "month"]
)
data class BudgetEntity(
    val userId: String,
    val month: String, // YYYY-MM
    val monthlyLimitPaise: Long,
    val categoryLimitsJson: String = "{}", // JSON map: { "Food": 500000, ... }
    val syncStatus: String = SyncStatus.PENDING_SYNC,
    val updatedAt: Long = System.currentTimeMillis()
)
