package com.ipomanager.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MasterDao {
    // ---- IPOs ----
    @Query("SELECT * FROM ipos WHERE archived_at IS NULL ORDER BY code")
    fun observeActiveIpos(): Flow<List<IpoEntity>>

    @Query("SELECT * FROM ipos ORDER BY code")
    fun observeAllIpos(): Flow<List<IpoEntity>>

    @Query("SELECT * FROM ipos WHERE id = :id")
    suspend fun getIpo(id: Long): IpoEntity?

    @Query("SELECT * FROM ipos WHERE code = :code")
    suspend fun getIpoByCode(code: String): IpoEntity?

    @Insert
    suspend fun insertIpo(entity: IpoEntity): Long

    @Update
    suspend fun updateIpo(entity: IpoEntity): Int

    @Query("UPDATE ipos SET archived_at = :now, updated_at = :now WHERE id = :id AND archived_at IS NULL")
    suspend fun archiveIpo(id: Long, now: Long): Int

    @Query("UPDATE ipos SET archived_at = NULL, updated_at = :now WHERE id = :id AND archived_at IS NOT NULL")
    suspend fun restoreIpo(id: Long, now: Long): Int

    @Query("SELECT COUNT(*) FROM applications WHERE ipo_id = :ipoId AND archived_at IS NULL")
    suspend fun countActiveApplicationsForIpo(ipoId: Long): Int

    // ---- Accounts ----
    @Query("SELECT * FROM accounts WHERE archived_at IS NULL ORDER BY code")
    fun observeActiveAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY code")
    fun observeAllAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getAccount(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE code = :code")
    suspend fun getAccountByCode(code: String): AccountEntity?

    @Insert
    suspend fun insertAccount(entity: AccountEntity): Long

    @Update
    suspend fun updateAccount(entity: AccountEntity): Int

    @Query("UPDATE accounts SET archived_at = :now, updated_at = :now WHERE id = :id AND archived_at IS NULL")
    suspend fun archiveAccount(id: Long, now: Long): Int

    @Query("UPDATE accounts SET archived_at = NULL, updated_at = :now WHERE id = :id AND archived_at IS NOT NULL")
    suspend fun restoreAccount(id: Long, now: Long): Int

    @Query("SELECT COUNT(*) FROM applications WHERE account_id = :accountId AND archived_at IS NULL")
    suspend fun countActiveApplicationsForAccount(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM fund_transfers WHERE sender_account_id = :accountId AND archived_at IS NULL")
    suspend fun countActiveTransfersForAccount(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM refunds WHERE released_to_account_id = :accountId AND archived_at IS NULL")
    suspend fun countActiveRefundsForAccount(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM returns WHERE received_in_account_id = :accountId AND archived_at IS NULL")
    suspend fun countActiveReturnsForAccount(accountId: Long): Int

    @Query("SELECT COUNT(*) FROM bank_credits WHERE account_id = :accountId AND archived_at IS NULL")
    suspend fun countActiveCreditsForAccount(accountId: Long): Int

    // ---- Applications ----
    @Query("SELECT * FROM applications WHERE archived_at IS NULL ORDER BY code")
    fun observeActiveApplications(): Flow<List<ApplicationEntity>>

    @Query("SELECT * FROM applications ORDER BY code")
    fun observeAllApplications(): Flow<List<ApplicationEntity>>

    @Query("SELECT * FROM applications WHERE id = :id")
    suspend fun getApplication(id: Long): ApplicationEntity?

    @Query("SELECT * FROM applications WHERE code = :code")
    suspend fun getApplicationByCode(code: String): ApplicationEntity?

    @Query(
        "SELECT COUNT(*) FROM applications WHERE archived_at IS NULL " +
            "AND application_number IS NOT NULL AND TRIM(application_number) = :number " +
            "AND id != :excludeId"
    )
    suspend fun countDuplicateApplicationNumber(number: String, excludeId: Long): Int

    @Insert
    suspend fun insertApplication(entity: ApplicationEntity): Long

    @Update
    suspend fun updateApplication(entity: ApplicationEntity): Int

    @Query("UPDATE applications SET archived_at = :now, updated_at = :now WHERE id = :id AND archived_at IS NULL")
    suspend fun archiveApplication(id: Long, now: Long): Int

    @Query("UPDATE applications SET archived_at = NULL, updated_at = :now WHERE id = :id AND archived_at IS NOT NULL")
    suspend fun restoreApplication(id: Long, now: Long): Int

    @Query("SELECT COUNT(*) FROM allotments WHERE application_id = :applicationId")
    suspend fun countAllotmentsForApplication(applicationId: Long): Int
}
