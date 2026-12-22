package com.ipomanager.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TradeDao {
    // ---- Allotments (one per application, hard-delete only) ----
    @Query("SELECT * FROM allotments ORDER BY code")
    fun observeAllotments(): Flow<List<AllotmentEntity>>

    @Query("SELECT * FROM allotments WHERE id = :id")
    suspend fun getAllotment(id: Long): AllotmentEntity?

    @Query("SELECT * FROM allotments WHERE application_id = :applicationId LIMIT 1")
    suspend fun getAllotmentByApplication(applicationId: Long): AllotmentEntity?

    @Query("SELECT * FROM allotments WHERE code = :code LIMIT 1")
    suspend fun getAllotmentByCode(code: String): AllotmentEntity?

    @Query("SELECT * FROM allotments WHERE application_id = :applicationId")
    suspend fun getAllotmentsForApplication(applicationId: Long): List<AllotmentEntity>

    @Insert
    suspend fun insertAllotment(entity: AllotmentEntity): Long

    @Update
    suspend fun updateAllotment(entity: AllotmentEntity): Int

    @Query("DELETE FROM allotments WHERE id = :id")
    suspend fun deleteAllotment(id: Long): Int

    // ---- Sales ----
    @Query("SELECT * FROM sales WHERE archived_at IS NULL ORDER BY code")
    fun observeActiveSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales ORDER BY code")
    fun observeAllSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales WHERE id = :id")
    suspend fun getSale(id: Long): SaleEntity?

    @Query("SELECT * FROM sales WHERE code = :code LIMIT 1")
    suspend fun getSaleByCode(code: String): SaleEntity?

    @Insert
    suspend fun insertSale(entity: SaleEntity): Long

    @Update
    suspend fun updateSale(entity: SaleEntity): Int

    @Query("UPDATE sales SET archived_at = :now, updated_at = :now WHERE id = :id AND archived_at IS NULL")
    suspend fun archiveSale(id: Long, now: Long): Int

    @Query("UPDATE sales SET archived_at = NULL, updated_at = :now WHERE id = :id AND archived_at IS NOT NULL")
    suspend fun restoreSale(id: Long, now: Long): Int

    @Query("SELECT COUNT(*) FROM sales WHERE application_id = :applicationId AND archived_at IS NULL")
    suspend fun countActiveSalesForApplication(applicationId: Long): Int

    @Query("SELECT * FROM sales WHERE application_id = :applicationId AND archived_at IS NULL ORDER BY code")
    suspend fun getActiveSalesForApplication(applicationId: Long): List<SaleEntity>

    @Query("SELECT COUNT(*) FROM bank_credits WHERE sale_id = :saleId AND archived_at IS NULL")
    suspend fun countActiveCreditsForSale(saleId: Long): Int

    // ---- Bank credits ----
    @Query("SELECT * FROM bank_credits WHERE archived_at IS NULL ORDER BY code")
    fun observeActiveCredits(): Flow<List<BankCreditEntity>>

    @Query("SELECT * FROM bank_credits ORDER BY code")
    fun observeAllCredits(): Flow<List<BankCreditEntity>>

    @Query("SELECT * FROM bank_credits WHERE id = :id")
    suspend fun getCredit(id: Long): BankCreditEntity?

    @Query("SELECT * FROM bank_credits WHERE code = :code LIMIT 1")
    suspend fun getCreditByCode(code: String): BankCreditEntity?

    @Insert
    suspend fun insertCredit(entity: BankCreditEntity): Long

    @Update
    suspend fun updateCredit(entity: BankCreditEntity): Int

    @Query("UPDATE bank_credits SET archived_at = :now, updated_at = :now WHERE id = :id AND archived_at IS NULL")
    suspend fun archiveCredit(id: Long, now: Long): Int

    @Query("UPDATE bank_credits SET archived_at = NULL, updated_at = :now WHERE id = :id AND archived_at IS NOT NULL")
    suspend fun restoreCredit(id: Long, now: Long): Int

    @Query("SELECT * FROM bank_credits WHERE sale_id = :saleId AND archived_at IS NULL ORDER BY code")
    suspend fun getActiveCreditsForSale(saleId: Long): List<BankCreditEntity>
}
