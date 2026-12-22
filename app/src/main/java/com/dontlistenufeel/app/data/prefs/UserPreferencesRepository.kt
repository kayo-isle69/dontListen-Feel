package com.dontlistenufeel.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "user_preferences"
)

class UserPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.userPreferencesDataStore

    val preferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            UserPreferences(
                themeMode = ThemeMode.fromStored(prefs[KEY_THEME_MODE]),
                amoledBlack = prefs[KEY_AMOLED_BLACK] ?: false,
                tempCacheCapMb = UserPreferences.clampTempCacheMb(
                    prefs[KEY_TEMP_CACHE_CAP_MB] ?: UserPreferences.DEFAULT_TEMP_CACHE_MB
                ),
                clearTempOnExit = prefs[KEY_CLEAR_TEMP_ON_EXIT] ?: false,
                includeLocalInOfflineShuffle = prefs[KEY_INCLUDE_LOCAL_OFFLINE] ?: true,
                excludeShortLocalClips = prefs[KEY_EXCLUDE_SHORT_CLIPS] ?: true,
                minLocalDurationSec = UserPreferences.clampMinLocalDurationSec(
                    prefs[KEY_MIN_LOCAL_DURATION_SEC] ?: UserPreferences.DEFAULT_MIN_LOCAL_DURATION_SEC
                ),
                excludedLocalFolders = prefs[KEY_EXCLUDED_LOCAL_FOLDERS] ?: emptySet(),
                headphoneControlsEnabled = prefs[KEY_HEADPHONE_CONTROLS_ENABLED] ?: true,
                cachedUsername = prefs[KEY_CACHED_USERNAME],
                onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        dataStore.edit { it[KEY_AMOLED_BLACK] = enabled }
    }

    suspend fun setTempCacheCapMb(capMb: Int) {
        dataStore.edit { it[KEY_TEMP_CACHE_CAP_MB] = UserPreferences.clampTempCacheMb(capMb) }
    }

    suspend fun setClearTempOnExit(enabled: Boolean) {
        dataStore.edit { it[KEY_CLEAR_TEMP_ON_EXIT] = enabled }
    }

    suspend fun setIncludeLocalInOfflineShuffle(enabled: Boolean) {
        dataStore.edit { it[KEY_INCLUDE_LOCAL_OFFLINE] = enabled }
    }

    suspend fun setExcludeShortLocalClips(enabled: Boolean) {
        dataStore.edit { it[KEY_EXCLUDE_SHORT_CLIPS] = enabled }
    }

    suspend fun setHeadphoneControlsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HEADPHONE_CONTROLS_ENABLED] = enabled }
    }

    suspend fun setCachedUsername(username: String?) {
        dataStore.edit { prefs ->
            if (username.isNullOrBlank()) prefs.remove(KEY_CACHED_USERNAME)
            else prefs[KEY_CACHED_USERNAME] = username.trim()
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun toggleExcludedLocalFolder(folderName: String) {
        val cleaned = folderName.trim()
        if (cleaned.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[KEY_EXCLUDED_LOCAL_FOLDERS] ?: emptySet()
            prefs[KEY_EXCLUDED_LOCAL_FOLDERS] = if (cleaned in current) current - cleaned else current + cleaned
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        private val KEY_TEMP_CACHE_CAP_MB = intPreferencesKey("temp_cache_cap_mb")
        private val KEY_CLEAR_TEMP_ON_EXIT = booleanPreferencesKey("clear_temp_on_exit")
        private val KEY_INCLUDE_LOCAL_OFFLINE = booleanPreferencesKey("include_local_offline")
        private val KEY_EXCLUDE_SHORT_CLIPS = booleanPreferencesKey("exclude_short_clips")
        private val KEY_MIN_LOCAL_DURATION_SEC = intPreferencesKey("min_local_duration_sec")
        private val KEY_EXCLUDED_LOCAL_FOLDERS = stringSetPreferencesKey("excluded_local_folders")
        private val KEY_HEADPHONE_CONTROLS_ENABLED = booleanPreferencesKey("headphone_controls_enabled")
        private val KEY_CACHED_USERNAME = stringPreferencesKey("cached_username")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}
