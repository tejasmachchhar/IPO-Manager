package com.ipomanager.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppPrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lastBackupAt: Long? = null,
    val lastBackupStatus: String? = null,
    val backupUri: String? = null,
    val backupIntervalDays: Int = 0,
)

class AppSettings(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val LAST_BACKUP = longPreferencesKey("last_backup_at")
        val LAST_BACKUP_STATUS = stringPreferencesKey("last_backup_status")
        val BACKUP_URI = stringPreferencesKey("backup_uri")
        val BACKUP_DAYS = stringPreferencesKey("backup_interval_days")
        val SAMPLE_LOADED = booleanPreferencesKey("sample_loaded")
    }

    val prefs: Flow<AppPrefs> = context.dataStore.data.map { p ->
        AppPrefs(
            themeMode = ThemeMode.entries.firstOrNull { it.name == p[Keys.THEME] } ?: ThemeMode.SYSTEM,
            lastBackupAt = p[Keys.LAST_BACKUP]?.takeIf { it > 0 },
            lastBackupStatus = p[Keys.LAST_BACKUP_STATUS],
            backupUri = p[Keys.BACKUP_URI],
            backupIntervalDays = p[Keys.BACKUP_DAYS]?.toIntOrNull() ?: 0,
        )
    }

    suspend fun setTheme(mode: ThemeMode) = context.dataStore.edit { it[Keys.THEME] = mode.name }

    suspend fun setLastBackup(at: Long, uri: String? = null, status: String = "Success") = context.dataStore.edit {
        it[Keys.LAST_BACKUP] = at
        it[Keys.LAST_BACKUP_STATUS] = status
        if (uri != null) it[Keys.BACKUP_URI] = uri
    }

    suspend fun setLastBackupStatus(status: String) = context.dataStore.edit {
        it[Keys.LAST_BACKUP_STATUS] = status
    }

    suspend fun setBackupSchedule(intervalDays: Int, uri: String?) = context.dataStore.edit {
        it[Keys.BACKUP_DAYS] = intervalDays.toString()
        if (uri != null) it[Keys.BACKUP_URI] = uri
    }

    suspend fun current(): AppPrefs = prefs.first()
}
