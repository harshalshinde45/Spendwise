package com.spendwise.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.spendwise.app.data.local.entity.SyncStatus
import com.spendwise.app.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Query("SELECT * FROM transactions WHERE userId = :userId AND isDeleted = 0 ORDER BY date DESC, createdAt DESC")
    fun observeAllForUser(userId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND isDeleted = 0 AND date LIKE :monthPrefix ORDER BY date DESC, createdAt DESC")
    fun observeForMonth(userId: String, monthPrefix: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND isDeleted = 0 AND date LIKE :monthPrefix ORDER BY date DESC, createdAt DESC")
    suspend fun getForMonthSync(userId: String, monthPrefix: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE userId = :userId AND clientId = :clientId LIMIT 1")
    suspend fun getByClientId(userId: String, clientId: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE userId = :userId AND serverId = :serverId LIMIT 1")
    suspend fun getByServerId(userId: String, serverId: String): TransactionEntity?

    @Query(
        "SELECT COUNT(*) FROM transactions WHERE userId = :userId AND isDeleted = 0 AND (" +
            "(:reference IS NOT NULL AND transactionReference = :reference) OR " +
            "(:fingerprint IS NOT NULL AND fingerprint = :fingerprint))"
    )
    suspend fun countPotentialDuplicates(userId: String, reference: String?, fingerprint: String?): Int

    @Query(
        "SELECT COUNT(*) FROM transactions WHERE userId = :userId AND isDeleted = 0 " +
            "AND amountPaise = :amountPaise AND type = :type AND createdAt >= :sinceTimestamp"
    )
    suspend fun countRecentSameAmount(userId: String, amountPaise: Long, type: String, sinceTimestamp: Long): Int

    @Query(
        "SELECT * FROM transactions WHERE userId = :userId AND " +
            "(syncStatus = '${SyncStatus.PENDING_SYNC}' OR syncStatus = '${SyncStatus.FAILED}' OR syncStatus = '${SyncStatus.LOCAL_ONLY}')"
    )
    suspend fun getUnsyncedForUser(userId: String): List<TransactionEntity>

    @Query(
        "SELECT COUNT(*) FROM transactions WHERE userId = :userId AND " +
            "(syncStatus = '${SyncStatus.PENDING_SYNC}' OR syncStatus = '${SyncStatus.LOCAL_ONLY}')"
    )
    fun observePendingCount(userId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM transactions WHERE userId = :userId AND syncStatus = '${SyncStatus.FAILED}'")
    fun observeFailedCount(userId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query(
        "UPDATE transactions SET isDeleted = 1, syncStatus = '${SyncStatus.PENDING_SYNC}', updatedAt = :timestamp " +
            "WHERE userId = :userId AND clientId = :clientId"
    )
    suspend fun markSoftDeleted(userId: String, clientId: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM transactions WHERE userId = :userId AND clientId = :clientId")
    suspend fun hardDelete(userId: String, clientId: String)

    @Query("DELETE FROM transactions WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)

    @Query(
        "UPDATE transactions SET syncStatus = :status, serverId = COALESCE(:serverId, serverId) " +
            "WHERE userId = :userId AND clientId = :clientId"
    )
    suspend fun updateSyncState(userId: String, clientId: String, status: String, serverId: String? = null)
}
