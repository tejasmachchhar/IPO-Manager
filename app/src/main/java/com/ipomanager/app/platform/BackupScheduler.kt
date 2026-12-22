package com.ipomanager.app.platform

import android.content.Context
import android.net.Uri
import com.ipomanager.app.IpoManagerApp
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Optional local scheduled backup to the user-chosen SAF destination. */
object BackupScheduler {
    const val UNIQUE_WORK = "ipo_scheduled_local_backup"

    fun schedule(context: Context, intervalDays: Int) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(UNIQUE_WORK)
        if (intervalDays <= 0) return
        val request = PeriodicWorkRequestBuilder<BackupWorker>(intervalDays.toLong(), TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(UNIQUE_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class BackupWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? IpoManagerApp ?: return Result.failure()
        val prefs = app.container.settings.current()
        val uri = prefs.backupUri?.let(Uri::parse)
        if (uri == null) {
            runCatching { app.container.settings.setLastBackupStatus("Failed: no backup destination is selected") }
            return Result.failure()
        }
        return try {
            val bytes = app.container.backupManager.createBackupBytes()
            app.container.backupManager.writeToUri(uri, bytes).getOrThrow()
            val now = System.currentTimeMillis()
            app.container.settings.setLastBackup(now, null, "Success (scheduled)")
            app.container.repository.logSystemEvent(
                "BACKUP", "SYSTEM", "BACKUP",
                mapOf("mode" to "scheduled", "bytes" to bytes.size, "uri" to uri.toString()),
                "Scheduled local backup",
            )
            Result.success()
        } catch (e: Exception) {
            runCatching {
                app.container.settings.setLastBackupStatus("Scheduled backup failed: ${e.message ?: e::class.simpleName}")
            }
            Result.retry()
        }
    }
}
