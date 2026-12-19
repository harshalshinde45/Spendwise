package com.spendwise.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "goals",
    indices = [Index(value = ["userId", "createdAt"])]
)
data class GoalEntity(
    @PrimaryKey val clientId: String = UUID.randomUUID().toString(),
    val serverId: String? = null,
    val userId: String,
    val name: String,
    val targetPaise: Long,
    val savedPaise: Long = 0L,
    val targetDate: String = "",
    val personalMessage: String = "",
    val category: String = "General",
    val syncStatus: String = SyncStatus.PENDING_SYNC,
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
