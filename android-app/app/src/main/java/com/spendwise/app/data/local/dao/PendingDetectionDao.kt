package com.spendwise.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.spendwise.app.data.local.entity.DetectionStatus
import com.spendwise.app.data.local.entity.PendingDetectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingDetectionDao {

    @Query("SELECT * FROM pending_detections WHERE userId = :userId AND status = '${DetectionStatus.PENDING}' ORDER BY detectedAt DESC")
    fun observePending(userId: String): Flow<List<PendingDetectionEntity>>

    @Query("SELECT COUNT(*) FROM pending_detections WHERE userId = :userId AND status = '${DetectionStatus.PENDING}'")
    fun observePendingCount(userId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_detections WHERE userId = :userId AND fingerprint = :fingerprint")
    suspend fun countByFingerprint(userId: String, fingerprint: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(detection: PendingDetectionEntity)

    @Query("UPDATE pending_detections SET status = :status WHERE userId = :userId AND id = :id")
    suspend fun updateStatus(userId: String, id: String, status: String)

    @Query("DELETE FROM pending_detections WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
