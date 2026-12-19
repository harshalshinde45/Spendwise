package com.spendwise.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.spendwise.app.data.local.entity.BudgetEntity
import com.spendwise.app.data.local.entity.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {

    @Query("SELECT * FROM budgets WHERE userId = :userId AND month = :month LIMIT 1")
    fun observeForMonth(userId: String, month: String): Flow<BudgetEntity?>

    @Query("SELECT * FROM budgets WHERE userId = :userId AND month = :month LIMIT 1")
    suspend fun getForMonthSync(userId: String, month: String): BudgetEntity?

    @Query("SELECT * FROM budgets WHERE userId = :userId ORDER BY month DESC")
    fun observeAllForUser(userId: String): Flow<List<BudgetEntity>>

    @Query(
        "SELECT * FROM budgets WHERE userId = :userId AND " +
            "(syncStatus = '${SyncStatus.PENDING_SYNC}' OR syncStatus = '${SyncStatus.FAILED}' OR syncStatus = '${SyncStatus.LOCAL_ONLY}')"
    )
    suspend fun getUnsyncedForUser(userId: String): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity)

    @Query("UPDATE budgets SET syncStatus = :status WHERE userId = :userId AND month = :month")
    suspend fun updateSyncStatus(userId: String, month: String, status: String)

    @Query("DELETE FROM budgets WHERE userId = :userId")
    suspend fun deleteAllForUser(userId: String)
}
