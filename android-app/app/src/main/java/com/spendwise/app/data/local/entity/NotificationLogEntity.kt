package com.spendwise.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "notification_logs",
    indices = [Index(value = ["userId", "createdAt"])]
)
data class NotificationLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val title: String,
    val body: String,
    val category: String, // BUDGET | UNUSUAL | SUBSCRIPTION | GOAL | SYNC | DETECTION
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
