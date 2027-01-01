package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "suomikortti_settings"
)

data class AppSettings(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val dailyNewLimit: Int = 20,
    val dailyReviewLimit: Int = 100,
    val dailyGoalReviews: Int = 30,
    val ttsSpeechRate: Float = 0.95f,
    val onboardingCompleted: Boolean = false,
    val geminiModel: String = "gemini-3.5-flash-lite",
    val customGeminiApiKey: String = "",
    val lastBackupAt: Long = 0L,
    val lastCloudSyncAt: Long = 0L,
    val settingsUpdatedAt: Long = 0L,
    val offlineGuestMode: Boolean = false
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val DAILY_NEW_LIMIT = intPreferencesKey("daily_new_limit")
        val DAILY_REVIEW_LIMIT = intPreferencesKey("daily_review_limit")
        val DAILY_GOAL = intPreferencesKey("daily_goal_reviews")
        val TTS_RATE = floatPreferencesKey("tts_speech_rate")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val CUSTOM_GEMINI_API_KEY = stringPreferencesKey("custom_gemini_api_key")
        val LAST_BACKUP = longPreferencesKey("last_backup_at")
        val LAST_CLOUD_SYNC = longPreferencesKey("last_cloud_sync_at")
        val SETTINGS_UPDATED_AT = longPreferencesKey("settings_updated_at")
        val OFFLINE_GUEST_MODE = booleanPreferencesKey("offline_guest_mode")
        val PENDING_DELETED_DECK_IDS = stringSetPreferencesKey("pending_deleted_deck_ids")
        val PENDING_DELETED_CARD_IDS = stringSetPreferencesKey("pending_deleted_card_ids")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themePreference = ThemePreference.fromCode(prefs[Keys.THEME]),
            dailyNewLimit = (prefs[Keys.DAILY_NEW_LIMIT] ?: 20).coerceIn(1, 200),
            dailyReviewLimit = (prefs[Keys.DAILY_REVIEW_LIMIT] ?: 100).coerceIn(5, 1000),
            dailyGoalReviews = (prefs[Keys.DAILY_GOAL] ?: 30).coerceIn(5, 500),
            ttsSpeechRate = (prefs[Keys.TTS_RATE] ?: 0.95f).coerceIn(0.5f, 1.5f),
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            geminiModel = prefs[Keys.GEMINI_MODEL] ?: "gemini-3.5-flash-lite",
            customGeminiApiKey = prefs[Keys.CUSTOM_GEMINI_API_KEY].orEmpty(),
            lastBackupAt = prefs[Keys.LAST_BACKUP] ?: 0L,
            lastCloudSyncAt = prefs[Keys.LAST_CLOUD_SYNC] ?: 0L,
            settingsUpdatedAt = prefs[Keys.SETTINGS_UPDATED_AT] ?: 0L,
            offlineGuestMode = prefs[Keys.OFFLINE_GUEST_MODE] ?: false
        )
    }

    suspend fun getCurrentSettings(): AppSettings = settingsFlow.first()

    suspend fun setThemePreference(theme: ThemePreference) {
        context.settingsDataStore.edit {
            it[Keys.THEME] = theme.code
            it[Keys.SETTINGS_UPDATED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun setDailyLimits(newLimit: Int, reviewLimit: Int, goalReviews: Int) {
        context.settingsDataStore.edit {
            it[Keys.DAILY_NEW_LIMIT] = newLimit.coerceIn(1, 200)
            it[Keys.DAILY_REVIEW_LIMIT] = reviewLimit.coerceIn(5, 1000)
            it[Keys.DAILY_GOAL] = goalReviews.coerceIn(5, 500)
            it[Keys.SETTINGS_UPDATED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        context.settingsDataStore.edit {
            it[Keys.TTS_RATE] = rate.coerceIn(0.5f, 1.5f)
            it[Keys.SETTINGS_UPDATED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[Keys.ONBOARDING_DONE] = completed }
    }

    suspend fun setGeminiModel(model: String) {
        context.settingsDataStore.edit {
            it[Keys.GEMINI_MODEL] = model
            it[Keys.SETTINGS_UPDATED_AT] = System.currentTimeMillis()
        }
    }

    suspend fun setCustomGeminiApiKey(apiKey: String) {
        context.settingsDataStore.edit { it[Keys.CUSTOM_GEMINI_API_KEY] = apiKey.trim() }
    }

    suspend fun setLastBackupAt(timestampMs: Long) {
        context.settingsDataStore.edit { it[Keys.LAST_BACKUP] = timestampMs }
    }

    suspend fun setLastCloudSyncAt(timestampMs: Long) {
        context.settingsDataStore.edit { it[Keys.LAST_CLOUD_SYNC] = timestampMs }
    }

    suspend fun setOfflineGuestMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.OFFLINE_GUEST_MODE] = enabled }
    }

    suspend fun applyRemotePreferences(
        themePreference: ThemePreference,
        dailyNewLimit: Int,
        dailyReviewLimit: Int,
        dailyGoalReviews: Int,
        ttsSpeechRate: Float,
        geminiModel: String,
        remoteUpdatedAt: Long
    ) {
        context.settingsDataStore.edit {
            it[Keys.THEME] = themePreference.code
            it[Keys.DAILY_NEW_LIMIT] = dailyNewLimit.coerceIn(1, 200)
            it[Keys.DAILY_REVIEW_LIMIT] = dailyReviewLimit.coerceIn(5, 1000)
            it[Keys.DAILY_GOAL] = dailyGoalReviews.coerceIn(5, 500)
            it[Keys.TTS_RATE] = ttsSpeechRate.coerceIn(0.5f, 1.5f)
            it[Keys.GEMINI_MODEL] = geminiModel
            it[Keys.SETTINGS_UPDATED_AT] = remoteUpdatedAt
        }
    }

    suspend fun addPendingDeletedDeckId(cloudDeckId: String) {
        context.settingsDataStore.edit {
            val current = it[Keys.PENDING_DELETED_DECK_IDS].orEmpty()
            it[Keys.PENDING_DELETED_DECK_IDS] = current + cloudDeckId
        }
    }

    suspend fun addPendingDeletedCardIds(cloudCardIds: Collection<String>) {
        if (cloudCardIds.isEmpty()) return
        context.settingsDataStore.edit {
            val current = it[Keys.PENDING_DELETED_CARD_IDS].orEmpty()
            it[Keys.PENDING_DELETED_CARD_IDS] = current + cloudCardIds
        }
    }

    suspend fun getPendingDeletedDeckIds(): Set<String> =
        context.settingsDataStore.data.first()[Keys.PENDING_DELETED_DECK_IDS].orEmpty()

    suspend fun getPendingDeletedCardIds(): Set<String> =
        context.settingsDataStore.data.first()[Keys.PENDING_DELETED_CARD_IDS].orEmpty()

    suspend fun removePendingDeletedDeckId(cloudDeckId: String) {
        context.settingsDataStore.edit {
            val current = it[Keys.PENDING_DELETED_DECK_IDS].orEmpty()
            it[Keys.PENDING_DELETED_DECK_IDS] = current - cloudDeckId
        }
    }

    suspend fun removePendingDeletedCardId(cloudCardId: String) {
        context.settingsDataStore.edit {
            val current = it[Keys.PENDING_DELETED_CARD_IDS].orEmpty()
            it[Keys.PENDING_DELETED_CARD_IDS] = current - cloudCardId
        }
    }

    suspend fun clearAllPendingTombstones() {
        context.settingsDataStore.edit {
            it.remove(Keys.PENDING_DELETED_DECK_IDS)
            it.remove(Keys.PENDING_DELETED_CARD_IDS)
        }
    }
}
