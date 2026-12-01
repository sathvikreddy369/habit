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
    val healthSyncLastTargetDate: String? = null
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
                healthSyncLastTargetDate = preferences[PreferencesKeys.HEALTH_SYNC_LAST_TARGET_DATE]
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
