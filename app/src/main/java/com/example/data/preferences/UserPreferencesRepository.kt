package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "saldo_preferences")

enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro"),
    DARK("Oscuro")
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val currencySymbol: String = "$",
    val driveEmail: String? = null,
    val driveBackupFileId: String? = null,
    val lastDriveSyncAt: Long? = null,
    val autoDriveSyncEnabled: Boolean = false,
    val lastKnownDriveRevision: Long = 0L,
    val lastKnownDriveModifiedTime: String? = null,
    val hasPendingLocalChanges: Boolean = false,
    val localChangeTimestamp: Long = 0L,
    val googleEmail: String? = null,
    val googleDisplayName: String? = null,
    val googlePhotoUrl: String? = null,
    val guestModeSkipped: Boolean = false,
    val pcWebAppUrl: String = "",
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val reminderSkipIfLoggedToday: Boolean = true,
    val lastLoggedTransactionAt: Long = 0L
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val DRIVE_EMAIL = stringPreferencesKey("drive_email")
        val DRIVE_BACKUP_FILE_ID = stringPreferencesKey("drive_backup_file_id")
        val LAST_DRIVE_SYNC_AT = longPreferencesKey("last_drive_sync_at")
        val AUTO_DRIVE_SYNC_ENABLED = booleanPreferencesKey("auto_drive_sync_enabled")
        val LAST_KNOWN_DRIVE_REVISION = longPreferencesKey("last_known_drive_revision")
        val LAST_KNOWN_DRIVE_MODIFIED_TIME = stringPreferencesKey("last_known_drive_modified_time")
        val HAS_PENDING_LOCAL_CHANGES = booleanPreferencesKey("has_pending_local_changes")
        val LOCAL_CHANGE_TIMESTAMP = longPreferencesKey("local_change_timestamp")
        val GOOGLE_EMAIL = stringPreferencesKey("google_email")
        val GOOGLE_DISPLAY_NAME = stringPreferencesKey("google_display_name")
        val GOOGLE_PHOTO_URL = stringPreferencesKey("google_photo_url")
        val GUEST_MODE_SKIPPED = booleanPreferencesKey("guest_mode_skipped")
        val PC_WEB_APP_URL = stringPreferencesKey("pc_web_app_url")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val REMINDER_SKIP_IF_LOGGED_TODAY = booleanPreferencesKey("reminder_skip_if_logged_today")
        val LAST_LOGGED_TRANSACTION_AT = longPreferencesKey("last_logged_transaction_at")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = ThemeMode.entries.firstOrNull { it.name == themeStr } ?: ThemeMode.SYSTEM
        UserPreferences(
            themeMode = theme,
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "$",
            driveEmail = prefs[Keys.DRIVE_EMAIL],
            driveBackupFileId = prefs[Keys.DRIVE_BACKUP_FILE_ID],
            lastDriveSyncAt = prefs[Keys.LAST_DRIVE_SYNC_AT],
            autoDriveSyncEnabled = prefs[Keys.AUTO_DRIVE_SYNC_ENABLED] ?: false,
            lastKnownDriveRevision = prefs[Keys.LAST_KNOWN_DRIVE_REVISION] ?: 0L,
            lastKnownDriveModifiedTime = prefs[Keys.LAST_KNOWN_DRIVE_MODIFIED_TIME],
            hasPendingLocalChanges = prefs[Keys.HAS_PENDING_LOCAL_CHANGES] ?: false,
            localChangeTimestamp = prefs[Keys.LOCAL_CHANGE_TIMESTAMP] ?: 0L,
            googleEmail = prefs[Keys.GOOGLE_EMAIL],
            googleDisplayName = prefs[Keys.GOOGLE_DISPLAY_NAME],
            googlePhotoUrl = prefs[Keys.GOOGLE_PHOTO_URL],
            guestModeSkipped = prefs[Keys.GUEST_MODE_SKIPPED] ?: false,
            pcWebAppUrl = prefs[Keys.PC_WEB_APP_URL] ?: "",
            reminderEnabled = prefs[Keys.REMINDER_ENABLED] ?: false,
            reminderHour = (prefs[Keys.REMINDER_HOUR] ?: 20).coerceIn(0, 23),
            reminderMinute = (prefs[Keys.REMINDER_MINUTE] ?: 0).coerceIn(0, 59),
            reminderSkipIfLoggedToday = prefs[Keys.REMINDER_SKIP_IF_LOGGED_TODAY] ?: true,
            lastLoggedTransactionAt = prefs[Keys.LAST_LOGGED_TRANSACTION_AT] ?: 0L
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setCurrencySymbol(symbol: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CURRENCY_SYMBOL] = symbol
        }
    }

    suspend fun setPcWebAppUrl(url: String) {
        context.dataStore.edit { prefs ->
            if (url.isBlank()) {
                prefs.remove(Keys.PC_WEB_APP_URL)
            } else {
                prefs[Keys.PC_WEB_APP_URL] = url.trim()
            }
        }
    }

    suspend fun setMovementReminderEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMINDER_ENABLED] = enabled
        }
    }

    suspend fun setMovementReminderTime(hour: Int, minute: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            prefs[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setReminderSkipIfLoggedToday(skip: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMINDER_SKIP_IF_LOGGED_TODAY] = skip
        }
    }

    suspend fun recordTransactionLoggedAt(timestamp: Long) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LAST_LOGGED_TRANSACTION_AT] ?: 0L
            if (timestamp > current) {
                prefs[Keys.LAST_LOGGED_TRANSACTION_AT] = timestamp
            }
        }
    }

    suspend fun saveGoogleUser(email: String, displayName: String, photoUrl: String?) {
        context.dataStore.edit { prefs ->
            prefs[Keys.GOOGLE_EMAIL] = email
            prefs[Keys.GOOGLE_DISPLAY_NAME] = displayName
            if (photoUrl != null) prefs[Keys.GOOGLE_PHOTO_URL] = photoUrl else prefs.remove(Keys.GOOGLE_PHOTO_URL)
            prefs[Keys.GUEST_MODE_SKIPPED] = false
        }
    }

    suspend fun setGuestModeSkipped(skipped: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.GUEST_MODE_SKIPPED] = skipped
        }
    }

    suspend fun clearGoogleUser(keepInApp: Boolean = true) {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.GOOGLE_EMAIL)
            prefs.remove(Keys.GOOGLE_DISPLAY_NAME)
            prefs.remove(Keys.GOOGLE_PHOTO_URL)
            prefs[Keys.GUEST_MODE_SKIPPED] = keepInApp
        }
    }

    suspend fun setAutoDriveSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_DRIVE_SYNC_ENABLED] = enabled
        }
    }

    suspend fun markLocalChangesPending(timestamp: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            prefs[Keys.HAS_PENDING_LOCAL_CHANGES] = true
            prefs[Keys.LOCAL_CHANGE_TIMESTAMP] = timestamp
        }
    }

    suspend fun updateDriveMetadata(
        email: String?,
        fileId: String?,
        syncAt: Long?,
        revision: Long? = null,
        modifiedTime: String? = null,
        clearPendingChanges: Boolean = false,
        autoSyncEnabled: Boolean? = null
    ) {
        context.dataStore.edit { prefs ->
            if (email != null) prefs[Keys.DRIVE_EMAIL] = email
            if (fileId != null) prefs[Keys.DRIVE_BACKUP_FILE_ID] = fileId
            if (syncAt != null) prefs[Keys.LAST_DRIVE_SYNC_AT] = syncAt
            if (revision != null) prefs[Keys.LAST_KNOWN_DRIVE_REVISION] = revision
            if (modifiedTime != null) prefs[Keys.LAST_KNOWN_DRIVE_MODIFIED_TIME] = modifiedTime
            if (clearPendingChanges) {
                prefs[Keys.HAS_PENDING_LOCAL_CHANGES] = false
            }
            if (autoSyncEnabled != null) {
                prefs[Keys.AUTO_DRIVE_SYNC_ENABLED] = autoSyncEnabled
            }
        }
    }

    suspend fun clearDriveConnection() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.DRIVE_EMAIL)
            prefs.remove(Keys.DRIVE_BACKUP_FILE_ID)
            prefs.remove(Keys.LAST_DRIVE_SYNC_AT)
            prefs[Keys.AUTO_DRIVE_SYNC_ENABLED] = false
            prefs.remove(Keys.LAST_KNOWN_DRIVE_REVISION)
            prefs.remove(Keys.LAST_KNOWN_DRIVE_MODIFIED_TIME)
            prefs[Keys.HAS_PENDING_LOCAL_CHANGES] = false
            prefs.remove(Keys.LOCAL_CHANGE_TIMESTAMP)
        }
    }
}
