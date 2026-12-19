package com.spendwise.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.spendwise.app.data.local.entity.SubscriptionEntity
import com.spendwise.app.data.local.entity.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface SubscriptionDao {

    @Query("SELECT * FROM subscriptions WHERE userId = :userId AND isDeleted = 0 ORDER BY nextDueDate ASC")
    fun observeAllForUser(userId: String): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions WHERE userId = :userId AND isDeleted = 0 ORDER BY nextDueDate ASC")
    suspend fun getAllSync(userId: String): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE userId = :userId AND clientId = :clientId LIMIT 1")
    suspend fun getByClientId(userId: String, clientId: String): SubscriptionEntity?

    @Query("SELECT * FROM subscriptions WHERE userId = :userId AND serverId = :serverId LIMIT 1")
    suspend fun getByServerId(userId: String, serverId: String): SubscriptionEntity?

    @Query(
        "SELECT * FROM subscriptions WHERE userId = :userId AND " +
            "(syncStatus = '${SyncStatus.PENDING_SYNC}' OR syncStatus = '${SyncStatus.FAILED}' OR syncStatus = '${SyncStatus.LOCAL_ONLY}')"
    )
    suspend fun getUnsyncedForUser(userId: String): List<SubscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(subscription: SubscriptionEntity)

    @Query("UPDATE subscriptions SET isDeleted = 1, syncStatus = '${SyncStatus.PENDING_SYNC}', updatedAt = :ts WHERE userId = :userId AND clientId = :clientId")
    suspend fun markSoftDeleted(userId: String, clientId: String, ts: Long = System.currentTimeMillis())

    @Query("UPDATE subscriptions SET syncStatus = :status, serverId = COALESCE(:serverId, serverId) WHERE userId = :userId AND clientId = :clientId")
    suspend fun updateSyncState(userId: String, clientId: String, status: String, serverId: String? = null)

    @Query("DELETE FROM subscriptions WHERE userId = :userId AND clientId = :clientId")
    suspend fun hardDelete(userId: String, clientId: String)

    @Query("DELETE FROM subscriptions WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
