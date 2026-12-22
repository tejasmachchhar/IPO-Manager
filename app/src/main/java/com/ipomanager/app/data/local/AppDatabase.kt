package com.ipomanager.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        IpoEntity::class,
        AccountEntity::class,
        ApplicationEntity::class,
        FundTransferEntity::class,
        FundAllocationEntity::class,
        RefundEntity::class,
        ReturnEntity::class,
        AllotmentEntity::class,
        SaleEntity::class,
        BankCreditEntity::class,
        AuditLogEntity::class,
        IdSequenceEntity::class,
        LookupValueEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun masterDao(): MasterDao
    abstract fun fundDao(): FundDao
    abstract fun tradeDao(): TradeDao
    abstract fun auditDao(): AuditDao

    companion object {
        const val DB_NAME = "ipo_manager.db"
        const val SCHEMA_VERSION = 1
        const val APP_VERSION = "1.0.0"
        val BACKUP_TABLES = listOf(
            "ipos", "accounts", "applications", "fund_transfers", "fund_allocations",
            "refunds", "returns", "allotments", "sales", "bank_credits", "audit_logs",
            "id_sequences", "lookup_values",
        )

        val ID_PREFIXES = listOf("IPO", "ACC", "APP", "TRF", "ALC", "RFD", "RET", "ALT", "SAL", "CRD")

        val AUDIT_TRIGGER_SQL: List<String> = listOf(
            "CREATE TRIGGER IF NOT EXISTS audit_logs_no_update " +
                "BEFORE UPDATE ON audit_logs " +
                "BEGIN SELECT RAISE(ABORT, 'audit_logs is append-only'); END",
            "CREATE TRIGGER IF NOT EXISTS audit_logs_no_delete " +
                "BEFORE DELETE ON audit_logs " +
                "BEGIN SELECT RAISE(ABORT, 'audit_logs is append-only'); END",
        )

        val DEFAULT_LOOKUPS: Map<String, List<String>> = mapOf(
            "APPLIED_THROUGH" to listOf("My App", "Friend's App", "Other"),
            "CATEGORY" to listOf("Retail", "HNI", "SHNI", "BHNI", "Other"),
            "TRANSFER_MODE" to listOf("UPI", "Bank Transfer", "Cash", "Other"),
            "APPLICATION_PLATFORM" to listOf("IPO App", "Broker App", "Bank App", "Other"),
            "BANK" to emptyList(),
        )

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, DB_NAME)
                .addCallback(SeedCallback)
                .build()

        fun buildInMemory(context: Context): AppDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, AppDatabase::class.java)
                .allowMainThreadQueries()
                .addCallback(SeedCallback)
                .build()

        private object SeedCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                for (sql in AUDIT_TRIGGER_SQL) db.execSQL(sql)
                seedLookupsAndSequences(db)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                // Restored backups must keep the append-only audit guarantee.
                for (sql in AUDIT_TRIGGER_SQL) db.execSQL(sql)
            }

            private fun seedLookupsAndSequences(db: SupportSQLiteDatabase) {
                for (prefix in ID_PREFIXES) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO id_sequences(prefix, last_number) VALUES (?, 0)",
                        arrayOf(prefix),
                    )
                }
                for ((key, values) in DEFAULT_LOOKUPS) {
                    values.forEachIndexed { index, value ->
                        db.execSQL(
                            "INSERT OR IGNORE INTO lookup_values(list_key, value, sort_order, is_active) " +
                                "VALUES (?, ?, ?, 1)",
                            arrayOf(key, value, index),
                        )
                    }
                }
            }
        }
    }
}
