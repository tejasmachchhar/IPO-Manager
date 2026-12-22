package com.ipomanager.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AuditDao {
    @Insert
    suspend fun insertAudit(entity: AuditLogEntity): Long

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC, id DESC")
    fun observeAudit(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC, id DESC")
    suspend fun getAllAudit(): List<AuditLogEntity>

    // ---- ID sequences ----
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensureSequence(entity: IdSequenceEntity): Long

    @Query("UPDATE id_sequences SET last_number = last_number + 1 WHERE prefix = :prefix")
    suspend fun incrementSequence(prefix: String)

    @Query("SELECT last_number FROM id_sequences WHERE prefix = :prefix")
    suspend fun getSequence(prefix: String): Int?

    @Query("UPDATE id_sequences SET last_number = :value WHERE prefix = :prefix AND last_number < :value")
    suspend fun advanceSequence(prefix: String, value: Int)

    @Query("SELECT * FROM id_sequences ORDER BY prefix")
    suspend fun getAllSequences(): List<IdSequenceEntity>

    // ---- Lookup values ----
    @Query("SELECT * FROM lookup_values WHERE list_key = :key ORDER BY sort_order, id")
    fun observeLookups(key: String): Flow<List<LookupValueEntity>>

    @Query("SELECT * FROM lookup_values ORDER BY list_key, sort_order, id")
    fun observeAllLookups(): Flow<List<LookupValueEntity>>

    @Query("SELECT * FROM lookup_values WHERE list_key = :key AND is_active = 1 ORDER BY sort_order, id")
    suspend fun getActiveLookups(key: String): List<LookupValueEntity>

    @Query("SELECT * FROM lookup_values WHERE list_key = :key ORDER BY sort_order, id")
    suspend fun getLookups(key: String): List<LookupValueEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLookup(entity: LookupValueEntity): Long

    @Query("UPDATE lookup_values SET is_active = :active WHERE id = :id")
    suspend fun setLookupActive(id: Long, active: Boolean): Int

    @Query("UPDATE lookup_values SET sort_order = :order WHERE id = :id")
    suspend fun setLookupOrder(id: Long, order: Int): Int
}
