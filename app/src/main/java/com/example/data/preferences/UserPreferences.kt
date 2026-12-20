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
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "examforge_prefs")

data class AppPreferencesState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val notificationsEnabled: Boolean = true,
    val languageCode: String = "en",
    val activeUserId: String? = null,
    val rememberSession: Boolean = true,
    val defaultQuestionCount: Int = 10,
    val defaultTimedMinutes: Int = 15,
    val lastSyncEpochMs: Long = 0L
)

class UserPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val LANGUAGE = stringPreferencesKey("language_code")
        val ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        val REMEMBER_SESSION = booleanPreferencesKey("remember_session")
        val DEFAULT_Q_COUNT = intPreferencesKey("default_question_count")
        val DEFAULT_MINUTES = intPreferencesKey("default_timed_minutes")
        val LAST_SYNC = longPreferencesKey("last_sync_epoch_ms")
    }

    val preferences: Flow<AppPreferencesState> = context.dataStore.data.map { prefs ->
        val themeRaw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        AppPreferencesState(
            themeMode = ThemeMode.entries.firstOrNull { it.name == themeRaw } ?: ThemeMode.SYSTEM,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
            languageCode = prefs[Keys.LANGUAGE] ?: "en",
            activeUserId = prefs[Keys.ACTIVE_USER_ID],
            rememberSession = prefs[Keys.REMEMBER_SESSION] ?: true,
            defaultQuestionCount = prefs[Keys.DEFAULT_Q_COUNT] ?: 10,
            defaultTimedMinutes = prefs[Keys.DEFAULT_MINUTES] ?: 15,
            lastSyncEpochMs = prefs[Keys.LAST_SYNC] ?: 0L
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS] = enabled }
    }

    suspend fun setLanguage(code: String) {
        context.dataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setActiveSession(userId: String?, remember: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMEMBER_SESSION] = remember
            if (userId != null && remember) {
                prefs[Keys.ACTIVE_USER_ID] = userId
            } else {
                prefs.remove(Keys.ACTIVE_USER_ID)
            }
        }
    }

    suspend fun clearSession() {
        context.dataStore.edit { it.remove(Keys.ACTIVE_USER_ID) }
    }

    suspend fun setLastSync(epochMs: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC] = epochMs }
    }

    suspend fun setDefaultQuizSettings(questionCount: Int, minutes: Int) {
        context.dataStore.edit {
            it[Keys.DEFAULT_Q_COUNT] = questionCount
            it[Keys.DEFAULT_MINUTES] = minutes
        }
    }
}
