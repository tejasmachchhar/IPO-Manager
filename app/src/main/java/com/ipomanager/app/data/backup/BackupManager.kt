package com.ipomanager.app.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.ipomanager.app.data.local.AppDatabase
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupInfo(
    val manifest: BackupManifest,
    val databaseBytes: ByteArray,
    val verifiedCounts: Map<String, Int>,
)

sealed class BackupValidation {
    data class Valid(val info: BackupInfo) : BackupValidation()
    data class Invalid(val reasons: List<String>) : BackupValidation()
}

class BackupManager(
    private val context: Context,
    private val dbProvider: () -> AppDatabase,
) {
    /** Consistent snapshot of the open SQLite database. */
    fun createBackupBytes(now: Long = System.currentTimeMillis()): ByteArray {
        val db = dbProvider()
        val sql = db.openHelper.writableDatabase
        // TRUNCATE checkpoints every WAL frame into the main database file and
        // truncates the WAL. Refuse to copy the main file if any reader/writer
        // prevented a complete checkpoint; the caller can retry.
        sql.query("PRAGMA wal_checkpoint(TRUNCATE)").use { c ->
            if (!c.moveToFirst()) error("Could not checkpoint database for backup")
            val busy = c.getInt(0)
            val logFrames = if (c.columnCount > 1) c.getInt(1) else 0
            val checkpointed = if (c.columnCount > 2) c.getInt(2) else logFrames
            if (busy != 0 || checkpointed != logFrames) {
                error("Database is busy; a complete backup snapshot could not be checkpointed")
            }
        }
        val file = context.getDatabasePath(AppDatabase.DB_NAME)
        val wal = File(file.path + "-wal")
        if (wal.exists() && wal.length() > 0L) {
            error("SQLite WAL was not truncated before backup; try again")
        }
        val bytes = file.readBytes()
        return BackupCodec.encode(
            databaseBytes = bytes,
            schemaVersion = AppDatabase.SCHEMA_VERSION,
            appVersion = AppDatabase.APP_VERSION,
            createdAt = now,
            rowCounts = rawCounts(db),
        )
    }

    fun rawCounts(db: AppDatabase = dbProvider()): Map<String, Int> {
        val out = linkedMapOf<String, Int>()
        val readable = db.openHelper.readableDatabase
        for (table in AppDatabase.BACKUP_TABLES) {
            readable.query("SELECT COUNT(*) FROM $table").use { c ->
                out[table] = if (c.moveToFirst()) c.getInt(0) else 0
            }
        }
        return out
    }

    fun writeToUri(uri: Uri, bytes: ByteArray): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: error("Could not open destination for writing")
    }

    fun readFromUri(uri: Uri, maxBytes: Int = 200 * 1024 * 1024): Result<ByteArray> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) error("Backup file is too large")
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: error("Could not open backup file")
        bytes
    }

    /** Full validation before restore touches live data. */
    fun validate(packageBytes: ByteArray): BackupValidation {
        val decoded = BackupCodec.decode(packageBytes, AppDatabase.SCHEMA_VERSION)
        if (decoded is BackupDecodeResult.Invalid) return BackupValidation.Invalid(decoded.reasons)
        val valid = decoded as BackupDecodeResult.Valid
        val reasons = mutableListOf<String>()
        val temp = File.createTempFile("restore_check_", ".db", context.cacheDir)
        var verifiedCounts: Map<String, Int> = emptyMap()
        try {
            temp.writeBytes(valid.databaseBytes)
            val sql = try {
                SQLiteDatabase.openDatabase(temp.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            } catch (e: Exception) {
                return BackupValidation.Invalid(listOf("Database cannot be opened: ${e.message}"))
            }
            sql.use { db ->
                val version = db.version
                if (version != valid.manifest.schemaVersion) {
                    reasons += "Database schema version v$version does not match manifest v${valid.manifest.schemaVersion}"
                }
                if (version > AppDatabase.SCHEMA_VERSION) {
                    reasons += "Database schema v$version is newer than supported v${AppDatabase.SCHEMA_VERSION}"
                }
                db.rawQuery("PRAGMA integrity_check", null).use { c ->
                    if (!c.moveToFirst() || c.getString(0) != "ok") reasons += "SQLite integrity check failed"
                }
                val fk = db.rawQuery("PRAGMA foreign_key_check", null).use { c -> c.count }
                if (fk > 0) reasons += "Foreign key check failed ($fk violation(s))"
                val counts = linkedMapOf<String, Int>()
                for (table in AppDatabase.BACKUP_TABLES) {
                    try {
                        db.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
                            counts[table] = if (c.moveToFirst()) c.getInt(0) else 0
                        }
                    } catch (e: Exception) {
                        reasons += "Missing expected table: $table"
                    }
                }
                for (table in AppDatabase.BACKUP_TABLES) {
                    if (table !in valid.manifest.rowCounts) {
                        reasons += "Missing row count metadata for table: $table"
                    }
                }
                for ((table, expected) in valid.manifest.rowCounts) {
                    val actual = counts[table] ?: continue
                    if (actual != expected) reasons += "$table row count mismatch (expected $expected, found $actual)"
                }
                val triggers = mutableSetOf<String>()
                db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'trigger'", null).use { c ->
                    while (c.moveToNext()) triggers += c.getString(0)
                }
                for (trigger in listOf("audit_logs_no_update", "audit_logs_no_delete")) {
                    if (trigger !in triggers) reasons += "Missing required audit trigger: $trigger"
                }
                verifiedCounts = counts
            }
        } catch (e: Exception) {
            reasons += "Validation error: ${e.message}"
        } finally {
            temp.delete()
        }
        return if (reasons.isEmpty()) BackupValidation.Valid(BackupInfo(valid.manifest, valid.databaseBytes, verifiedCounts))
        else BackupValidation.Invalid(reasons)
    }

    fun suggestedName(now: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        return "IPO_Manager_backup_$stamp.ipobak"
    }

    fun backupDisplayName(now: Long = System.currentTimeMillis()): String =
        "IPO backup " + SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US).format(Date(now))
}
