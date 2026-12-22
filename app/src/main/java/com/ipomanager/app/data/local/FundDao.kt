package com.ipomanager.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FundDao {
    // ---- Transfers ----
    @Query("SELECT * FROM fund_transfers WHERE archived_at IS NULL ORDER BY code")
    fun observeActiveTransfers(): Flow<List<FundTransferEntity>>

    @Query("SELECT * FROM fund_transfers ORDER BY code")
    fun observeAllTransfers(): Flow<List<FundTransferEntity>>

    @Query("SELECT * FROM fund_transfers WHERE id = :id")
    suspend fun getTransfer(id: Long): FundTransferEntity?

    @Query("SELECT * FROM fund_transfers WHERE id = :id AND archived_at IS NULL")
    suspend fun getActiveTransfer(id: Long): FundTransferEntity?

    @Query("SELECT * FROM fund_transfers WHERE code = :code LIMIT 1")
    suspend fun getTransferByCode(code: String): FundTransferEntity?

    @Insert
    suspend fun insertTransfer(entity: FundTransferEntity): Long

    @Update
    suspend fun updateTransfer(entity: FundTransferEntity): Int

    @Query("UPDATE fund_transfers SET archived_at = :now, updated_at = :now WHERE id = :id AND archived_at IS NULL")
    suspend fun archiveTransfer(id: Long, now: Long): Int

    @Query("UPDATE fund_transfers SET archived_at = NULL, updated_at = :now WHERE id = :id AND archived_at IS NOT NULL")
    suspend fun restoreTransfer(id: Long, now: Long): Int

    @Query("SELECT COUNT(*) FROM fund_allocations WHERE transfer_id = :transferId AND archived_at IS NULL")
    suspend fun countActiveAllocationsForTransfer(transferId: Long): Int

    @Query(
        "SELECT COUNT(*) FROM returns WHERE transfer_id = :transferId AND archived_at IS NULL " +
            "AND status = 'RECEIVED'"
    )
    suspend fun countActiveReceivedReturnsForTransfer(transferId: Long): Int

    @Query("SELECT * FROM fund_allocations WHERE transfer_id = :transferId AND archived_at IS NULL ORDER BY code")
    suspend fun getActiveAllocationsForTransfer(transferId: Long): List<FundAllocationEntity>

    // ---- Allocations ----
    @Query("SELECT * FROM fund_allocations WHERE archived_at IS NULL ORDER BY code")
    fun observeActiveAllocations(): Flow<List<FundAllocationEntity>>

    @Query("SELECT * FROM fund_allocations ORDER BY code")
    fun observeAllAllocations(): Flow<List<FundAllocationEntity>>

    @Query("SELECT * FROM fund_allocations WHERE id = :id")
    suspend fun getAllocation(id: Long): FundAllocationEntity?

    @Query("SELECT * FROM fund_allocations WHERE code = :code LIMIT 1")
    suspend fun getAllocationByCode(code: String): FundAllocationEntity?

    @Insert
    suspend fun insertAllocation(entity: FundAllocationEntity): Long

    @Update
    suspend fun updateAllocation(entity: FundAllocationEntity): Int

    @Query("UPDATE fund_allocations SET archived_at = :now, updated_at = :now WHERE id = :id AND archived_at IS NULL")
    suspend fun archiveAllocation(id: Long, now: Long): Int

    @Query("UPDATE fund_allocations SET archived_at = NULL, updated_at = :now WHERE id = :id AND archived_at IS NOT NULL")
    suspend fun restoreAllocation(id: Long, now: Long): Int

    @Query("SELECT COUNT(*) FROM fund_allocations WHERE application_id = :applicationId AND archived_at IS NULL")
    suspend fun countActiveAllocationsForApplication(applicationId: Long): Int

    @Query("SELECT * FROM fund_allocations WHERE application_id = :applicationId AND archived_at IS NULL ORDER BY code")
    suspend fun getActiveAllocationsForApplication(applicationId: Long): List<FundAllocationEntity>

    // ---- Refunds ----
    @Query("SELECT * FROM refunds WHERE archived_at IS NULL ORDER BY code")
    fun observeActiveRefunds(): Flow<List<RefundEntity>>

    @Query("SELECT * FROM refunds ORDER BY code")
    fun observeAllRefunds(): Flow<List<RefundEntity>>

    @Query("SELECT * FROM refunds WHERE id = :id")
    suspend fun getRefund(id: Long): RefundEntity?

    @Query("SELECT * FROM refunds WHERE code = :code LIMIT 1")
    suspend fun getRefundByCode(code: String): RefundEntity?

    @Insert
    suspend fun insertRefund(entity: RefundEntity): Long

    @Update
    suspend fun updateRefund(entity: RefundEntity): Int

    @Query("UPDATE refunds SET archived_at = :now, updated_at = :now WHERE id = :id AND archived_at IS NULL")
    suspend fun archiveRefund(id: Long, now: Long): Int

    @Query("UPDATE refunds SET archived_at = NULL, updated_at = :now WHERE id = :id AND archived_at IS NOT NULL")
    suspend fun restoreRefund(id: Long, now: Long): Int

    @Query("SELECT COUNT(*) FROM refunds WHERE application_id = :applicationId AND archived_at IS NULL")
    suspend fun countActiveRefundsForApplication(applicationId: Long): Int

    @Query("SELECT * FROM refunds WHERE application_id = :applicationId AND archived_at IS NULL ORDER BY code")
    suspend fun getActiveRefundsForApplication(applicationId: Long): List<RefundEntity>

    // ---- Returns ----
    @Query("SELECT * FROM returns WHERE archived_at IS NULL ORDER BY code")
    fun observeActiveReturns(): Flow<List<ReturnEntity>>

    @Query("SELECT * FROM returns ORDER BY code")
    fun observeAllReturns(): Flow<List<ReturnEntity>>

    @Query("SELECT * FROM returns WHERE id = :id")
    suspend fun getReturn(id: Long): ReturnEntity?

    @Query("SELECT * FROM returns WHERE code = :code LIMIT 1")
    suspend fun getReturnByCode(code: String): ReturnEntity?

    @Insert
    suspend fun insertReturn(entity: ReturnEntity): Long

    @Update
    suspend fun updateReturn(entity: ReturnEntity): Int

    @Query("UPDATE returns SET archived_at = :now, updated_at = :now WHERE id = :id AND archived_at IS NULL")
    suspend fun archiveReturn(id: Long, now: Long): Int

    @Query("UPDATE returns SET archived_at = NULL, updated_at = :now WHERE id = :id AND archived_at IS NOT NULL")
    suspend fun restoreReturn(id: Long, now: Long): Int
}
