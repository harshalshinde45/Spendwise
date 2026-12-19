package com.spendwise.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.spendwise.app.data.local.entity.GoalEntity
import com.spendwise.app.data.local.entity.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {

    @Query("SELECT * FROM goals WHERE userId = :userId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observeAllForUser(userId: String): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE userId = :userId AND isDeleted = 0 ORDER BY createdAt DESC")
    suspend fun getAllSync(userId: String): List<GoalEntity>

    @Query("SELECT * FROM goals WHERE userId = :userId AND clientId = :clientId LIMIT 1")
    suspend fun getByClientId(userId: String, clientId: String): GoalEntity?

    @Query("SELECT * FROM goals WHERE userId = :userId AND serverId = :serverId LIMIT 1")
    suspend fun getByServerId(userId: String, serverId: String): GoalEntity?

    @Query(
        "SELECT * FROM goals WHERE userId = :userId AND " +
            "(syncStatus = '${SyncStatus.PENDING_SYNC}' OR syncStatus = '${SyncStatus.FAILED}' OR syncStatus = '${SyncStatus.LOCAL_ONLY}')"
    )
    suspend fun getUnsyncedForUser(userId: String): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: GoalEntity)

    @Query("UPDATE goals SET isDeleted = 1, syncStatus = '${SyncStatus.PENDING_SYNC}', updatedAt = :ts WHERE userId = :userId AND clientId = :clientId")
    suspend fun markSoftDeleted(userId: String, clientId: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE goals SET syncStatus = :status, serverId = COALESCE(:serverId, serverId) WHERE userId = :userId AND clientId = :clientId")
    suspend fun updateSyncState(userId: String, clientId: String, status: String, serverId: String? = null)

    @Query("DELETE FROM goals WHERE userId = :userId AND clientId = :clientId")
    suspend fun hardDelete(userId: String, clientId: String)

    @Query("DELETE FROM goals WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
