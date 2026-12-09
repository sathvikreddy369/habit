package com.habit1.app.data.local.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

data class UserPreferences(
    val themeMode: String = "SYSTEM", // "SYSTEM", "LIGHT", "DARK", "AMOLED"
    val notificationsEnabled: Boolean = true,
    val firstRunCompleted: Boolean = false,
    val dailyReviewEnabled: Boolean = false,
    val dailyReviewTime: String = "21:00",
    val categoryGroupingEnabled: Boolean = false,
    val appLockEnabled: Boolean = false,
    val appLockTimeout: String = "IMMEDIATELY",
    val healthSyncEnabled: Boolean = false,
    val healthSyncLastTimestamp: Long? = null,
    val healthSyncLastStatus: String? = null,
    val healthSyncLastSteps: Long? = null,
    val healthSyncLastTargetDate: String? = null,
    val routineGroupingEnabled: Boolean = false,
    val autoBackupEnabled: Boolean = false,
    val autoBackupTreeUri: String? = null,
    val autoBackupLastTimestamp: Long? = null,
    val accentColorHex: String = "#FF2D2D",
    val precisionDotMatrix: Boolean = true,
    val leetcodeSyncEnabled: Boolean = false,
    val leetcodeUsername: String = "",
    val leetcodeAutoComplete: Boolean = true,
    val leetcodeLastPotdTitle: String? = null,
    val leetcodeLastPotdDifficulty: String? = null,
    val leetcodeLastPotdSlug: String? = null,
    val leetcodeLastPotdDate: String? = null,
    val leetcodeLastPotdSolved: Boolean = false,
    val leetcodeLastCheckEpochMillis: Long? = null,
    val leetcodeLastCheckStatus: String? = null,
    val networkAuditLogJson: String = "[]"
) {
    val eveningDigestEnabled: Boolean get() = dailyReviewEnabled
    val eveningDigestTime: String get() = dailyReviewTime
}

open class UserPreferencesDataStore(private val context: Context) {

    private object PreferencesKeys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val FIRST_RUN_COMPLETED = booleanPreferencesKey("first_run_completed")
        val DAILY_REVIEW_ENABLED = booleanPreferencesKey("daily_review_enabled")
        val DAILY_REVIEW_TIME = stringPreferencesKey("daily_review_time")
        val CATEGORY_GROUPING_ENABLED = booleanPreferencesKey("category_grouping_enabled")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_TIMEOUT = stringPreferencesKey("app_lock_timeout")
        val HEALTH_SYNC_ENABLED = booleanPreferencesKey("health_sync_enabled")
        val HEALTH_SYNC_LAST_TIMESTAMP = longPreferencesKey("health_sync_last_timestamp")
        val HEALTH_SYNC_LAST_STATUS = stringPreferencesKey("health_sync_last_status")
        val HEALTH_SYNC_LAST_STEPS = longPreferencesKey("health_sync_last_steps")
        val HEALTH_SYNC_LAST_TARGET_DATE = stringPreferencesKey("health_sync_last_target_date")
        val ROUTINE_GROUPING_ENABLED = booleanPreferencesKey("routine_grouping_enabled")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val AUTO_BACKUP_TREE_URI = stringPreferencesKey("auto_backup_tree_uri")
        val AUTO_BACKUP_LAST_TIMESTAMP = longPreferencesKey("auto_backup_last_timestamp")
        val ACCENT_COLOR_HEX = stringPreferencesKey("accent_color_hex")
        val PRECISION_DOT_MATRIX = booleanPreferencesKey("precision_dot_matrix")
        val LEETCODE_SYNC_ENABLED = booleanPreferencesKey("leetcode_sync_enabled")
        val LEETCODE_USERNAME = stringPreferencesKey("leetcode_username")
        val LEETCODE_AUTO_COMPLETE = booleanPreferencesKey("leetcode_auto_complete")
        val LEETCODE_LAST_POTD_TITLE = stringPreferencesKey("leetcode_last_potd_title")
        val LEETCODE_LAST_POTD_DIFFICULTY = stringPreferencesKey("leetcode_last_potd_difficulty")
        val LEETCODE_LAST_POTD_SLUG = stringPreferencesKey("leetcode_last_potd_slug")
        val LEETCODE_LAST_POTD_DATE = stringPreferencesKey("leetcode_last_potd_date")
        val LEETCODE_LAST_POTD_SOLVED = booleanPreferencesKey("leetcode_last_potd_solved")
        val LEETCODE_LAST_CHECK_MILLIS = longPreferencesKey("leetcode_last_check_millis")
        val LEETCODE_LAST_CHECK_STATUS = stringPreferencesKey("leetcode_last_check_status")
        val NETWORK_AUDIT_LOG_JSON = stringPreferencesKey("network_audit_log_json")
    }

    open val userPreferencesFlow: Flow<UserPreferences> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            UserPreferences(
                themeMode = preferences[PreferencesKeys.THEME_MODE] ?: "SYSTEM",
                notificationsEnabled = preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] ?: true,
                firstRunCompleted = preferences[PreferencesKeys.FIRST_RUN_COMPLETED] ?: false,
                dailyReviewEnabled = preferences[PreferencesKeys.DAILY_REVIEW_ENABLED] ?: false,
                dailyReviewTime = preferences[PreferencesKeys.DAILY_REVIEW_TIME] ?: "21:00",
                categoryGroupingEnabled = preferences[PreferencesKeys.CATEGORY_GROUPING_ENABLED] ?: false,
                appLockEnabled = preferences[PreferencesKeys.APP_LOCK_ENABLED] ?: false,
                appLockTimeout = preferences[PreferencesKeys.APP_LOCK_TIMEOUT] ?: "IMMEDIATELY",
                healthSyncEnabled = preferences[PreferencesKeys.HEALTH_SYNC_ENABLED] ?: false,
                healthSyncLastTimestamp = preferences[PreferencesKeys.HEALTH_SYNC_LAST_TIMESTAMP],
                healthSyncLastStatus = preferences[PreferencesKeys.HEALTH_SYNC_LAST_STATUS],
                healthSyncLastSteps = preferences[PreferencesKeys.HEALTH_SYNC_LAST_STEPS],
                healthSyncLastTargetDate = preferences[PreferencesKeys.HEALTH_SYNC_LAST_TARGET_DATE],
                routineGroupingEnabled = preferences[PreferencesKeys.ROUTINE_GROUPING_ENABLED] ?: false,
                autoBackupEnabled = preferences[PreferencesKeys.AUTO_BACKUP_ENABLED] ?: false,
                autoBackupTreeUri = preferences[PreferencesKeys.AUTO_BACKUP_TREE_URI],
                autoBackupLastTimestamp = preferences[PreferencesKeys.AUTO_BACKUP_LAST_TIMESTAMP],
                accentColorHex = preferences[PreferencesKeys.ACCENT_COLOR_HEX] ?: "#FF2D2D",
                precisionDotMatrix = preferences[PreferencesKeys.PRECISION_DOT_MATRIX] ?: true,
                leetcodeSyncEnabled = preferences[PreferencesKeys.LEETCODE_SYNC_ENABLED] ?: false,
                leetcodeUsername = preferences[PreferencesKeys.LEETCODE_USERNAME] ?: "",
                leetcodeAutoComplete = preferences[PreferencesKeys.LEETCODE_AUTO_COMPLETE] ?: true,
                leetcodeLastPotdTitle = preferences[PreferencesKeys.LEETCODE_LAST_POTD_TITLE],
                leetcodeLastPotdDifficulty = preferences[PreferencesKeys.LEETCODE_LAST_POTD_DIFFICULTY],
                leetcodeLastPotdSlug = preferences[PreferencesKeys.LEETCODE_LAST_POTD_SLUG],
                leetcodeLastPotdDate = preferences[PreferencesKeys.LEETCODE_LAST_POTD_DATE],
                leetcodeLastPotdSolved = preferences[PreferencesKeys.LEETCODE_LAST_POTD_SOLVED] ?: false,
                leetcodeLastCheckEpochMillis = preferences[PreferencesKeys.LEETCODE_LAST_CHECK_MILLIS],
                leetcodeLastCheckStatus = preferences[PreferencesKeys.LEETCODE_LAST_CHECK_STATUS],
                networkAuditLogJson = preferences[PreferencesKeys.NETWORK_AUDIT_LOG_JSON] ?: "[]"
            )
        }

    open suspend fun updateThemeMode(themeMode: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.THEME_MODE] = themeMode
        }
    }

    open suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    open suspend fun setFirstRunCompleted(completed: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.FIRST_RUN_COMPLETED] = completed
        }
    }

    open suspend fun updateDailyReviewSettings(enabled: Boolean, time: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.DAILY_REVIEW_ENABLED] = enabled
            preferences[PreferencesKeys.DAILY_REVIEW_TIME] = time
        }
    }

    open suspend fun updateRoutineGroupingEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.ROUTINE_GROUPING_ENABLED] = enabled
        }
    }

    open suspend fun updateAutoBackupSettings(enabled: Boolean, treeUri: String?) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_BACKUP_ENABLED] = enabled
            if (treeUri != null) {
                preferences[PreferencesKeys.AUTO_BACKUP_TREE_URI] = treeUri
            } else {
                preferences.remove(PreferencesKeys.AUTO_BACKUP_TREE_URI)
            }
        }
    }

    open suspend fun updateAutoBackupLastTimestamp(timestamp: Long) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_BACKUP_LAST_TIMESTAMP] = timestamp
        }
    }

    open suspend fun updateAccentColorHex(hex: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.ACCENT_COLOR_HEX] = hex
        }
    }

    open suspend fun updatePrecisionDotMatrix(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.PRECISION_DOT_MATRIX] = enabled
        }
    }

    open suspend fun updateLeetCodeConfig(
        enabled: Boolean,
        username: String,
        autoComplete: Boolean
    ) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LEETCODE_SYNC_ENABLED] = enabled
            preferences[PreferencesKeys.LEETCODE_USERNAME] = username.trim()
            preferences[PreferencesKeys.LEETCODE_AUTO_COMPLETE] = autoComplete
        }
    }

    open suspend fun updateLeetCodeSyncResult(
        timestamp: Long,
        status: String,
        potdTitle: String?,
        potdDifficulty: String?,
        potdSlug: String?,
        potdDate: String?,
        solved: Boolean
    ) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.LEETCODE_LAST_CHECK_MILLIS] = timestamp
            preferences[PreferencesKeys.LEETCODE_LAST_CHECK_STATUS] = status
            preferences[PreferencesKeys.LEETCODE_LAST_POTD_SOLVED] = solved
            if (potdTitle != null) preferences[PreferencesKeys.LEETCODE_LAST_POTD_TITLE] = potdTitle
            if (potdDifficulty != null) preferences[PreferencesKeys.LEETCODE_LAST_POTD_DIFFICULTY] = potdDifficulty
            if (potdSlug != null) preferences[PreferencesKeys.LEETCODE_LAST_POTD_SLUG] = potdSlug
            if (potdDate != null) preferences[PreferencesKeys.LEETCODE_LAST_POTD_DATE] = potdDate
        }
    }

    open suspend fun updateNetworkAuditLogJson(json: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.NETWORK_AUDIT_LOG_JSON] = json
        }
    }

    open suspend fun updateEveningDigestSettings(enabled: Boolean, time: String) {
        updateDailyReviewSettings(enabled, time)
    }

    open suspend fun updateCategoryGroupingEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.CATEGORY_GROUPING_ENABLED] = enabled
        }
    }

    open suspend fun updateAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_LOCK_ENABLED] = enabled
        }
    }

    open suspend fun updateAppLockTimeout(timeout: String) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_LOCK_TIMEOUT] = timeout
        }
    }

    open suspend fun updateHealthSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HEALTH_SYNC_ENABLED] = enabled
        }
    }

    open suspend fun updateHealthSyncResult(
        timestamp: Long,
        status: String,
        steps: Long?,
        targetDate: String?
    ) {
        context.dataStore.edit { preferences ->
            preferences[PreferencesKeys.HEALTH_SYNC_LAST_TIMESTAMP] = timestamp
            preferences[PreferencesKeys.HEALTH_SYNC_LAST_STATUS] = status
            if (steps != null) {
                preferences[PreferencesKeys.HEALTH_SYNC_LAST_STEPS] = steps
            } else {
                preferences.remove(PreferencesKeys.HEALTH_SYNC_LAST_STEPS)
            }
            if (targetDate != null) {
                preferences[PreferencesKeys.HEALTH_SYNC_LAST_TARGET_DATE] = targetDate
            } else {
                preferences.remove(PreferencesKeys.HEALTH_SYNC_LAST_TARGET_DATE)
            }
        }
    }

    open suspend fun clear() {
        context.dataStore.edit { preferences ->
            preferences.clear()
        }
    }
}
