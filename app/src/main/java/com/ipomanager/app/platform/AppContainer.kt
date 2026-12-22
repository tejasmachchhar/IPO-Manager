package com.ipomanager.app.platform

import android.content.Context
import com.ipomanager.app.data.backup.BackupManager
import com.ipomanager.app.data.csv.ImportService
import com.ipomanager.app.data.local.AppDatabase
import com.ipomanager.app.data.prefs.AppSettings
import com.ipomanager.app.data.repository.LedgerRepository
import java.io.File

/** Manual dependency container; survives Activity recreation. */
class AppContainer(private val context: Context) {
    var database: AppDatabase = AppDatabase.build(context)
        private set
    var repository: LedgerRepository = LedgerRepository(database)
        private set
    var importService: ImportService = ImportService(database, repository)
        private set
    val settings: AppSettings = AppSettings(context)
    var backupManager: BackupManager = BackupManager(context) { database }
        private set

    /**
     * Replace the live DB with validated backup bytes. Closing the Room
     * database first checkpoints every WAL frame into the main file; that main
     * file is copied to cache as the safety copy before the staged backup is
     * moved into place. On any failure the safety copy is put back and the
     * database is reopened so live data is not left closed or missing.
     * Caller recreates the Activity after this returns so all Flows rebind.
     */
    fun restoreDatabase(bytes: ByteArray): File {
        val dbFile = context.getDatabasePath(AppDatabase.DB_NAME)
        val safety = File(context.cacheDir, "pre_restore_safety_${System.currentTimeMillis()}.db")
        val staged = File(dbFile.parentFile, "${dbFile.name}.restore_stage")
        database.close()
        try {
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            if (dbFile.exists()) dbFile.copyTo(safety, overwrite = true)
            dbFile.parentFile?.mkdirs()
            staged.writeBytes(bytes)
            try {
                java.nio.file.Files.move(
                    staged.toPath(),
                    dbFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Exception) {
                staged.copyTo(dbFile, overwrite = true)
                staged.delete()
            }
            rebindDatabase()
            return safety
        } catch (e: Exception) {
            runCatching { staged.delete() }
            runCatching {
                if (safety.exists()) safety.copyTo(dbFile, overwrite = true)
            }
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            rebindDatabase()
            throw e
        }
    }

    private fun rebindDatabase() {
        database = AppDatabase.build(context)
        repository = LedgerRepository(database)
        importService = ImportService(database, repository)
        backupManager = BackupManager(context) { database }
    }
}
