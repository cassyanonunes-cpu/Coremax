package com.coremax.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChangeRecordDao {

    @Insert
    suspend fun insert(entity: ChangeRecordEntity): Long

    @Query(
        "UPDATE change_journal SET status = :status, observedValue = :observedValue, " +
            "errorMessage = :errorMessage, updatedAt = :updatedAt WHERE id = :id",
    )
    suspend fun updateStatus(
        id: Long,
        status: String,
        observedValue: String?,
        errorMessage: String?,
        updatedAt: Long,
    )

    @Query("SELECT * FROM change_journal ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<ChangeRecordEntity>>

    @Query("SELECT * FROM change_journal ORDER BY createdAt DESC, id DESC")
    suspend fun findAll(): List<ChangeRecordEntity>

    @Query(
        "SELECT * FROM change_journal WHERE status IN ('APPLIED', 'VERIFIED', 'RESTORE_FAILED') " +
            "ORDER BY id DESC",
    )
    suspend fun findActive(): List<ChangeRecordEntity>

    @Query(
        "SELECT * FROM change_journal WHERE target = :target AND status IN ('APPLIED', 'VERIFIED', 'RESTORE_FAILED') " +
            "ORDER BY id DESC",
    )
    suspend fun findActiveForTarget(target: String): List<ChangeRecordEntity>

    @Query("SELECT * FROM change_journal WHERE status = :status ORDER BY createdAt ASC")
    suspend fun findByStatus(status: String): List<ChangeRecordEntity>
}
