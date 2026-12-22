package com.example.intervaltimer.reminder

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.intervaltimer.util.TimerConstants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.restReminderDataStore: DataStore<Preferences> by preferencesDataStore(name = "rest_reminder_prefs")

/**
 * 休息提醒设置持久化（独立 DataStore，避免与计时会话配置互相影响）。
 */
class RestReminderStore(private val context: Context) {

    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val START_MINUTES = intPreferencesKey("start_minutes")
        val END_MINUTES = intPreferencesKey("end_minutes")
        val INTERVAL_MINUTES = intPreferencesKey("interval_minutes")
        val INTENSITY = stringPreferencesKey("intensity")
        val HIGH_RELIABILITY = booleanPreferencesKey("high_reliability")
        val SILENCE_UNTIL = longPreferencesKey("silence_until")
    }

    val settings: Flow<RestReminderSettings> = context.restReminderDataStore.data.map { prefs ->
        RestReminderSettings(
            enabled = prefs[Keys.ENABLED] ?: false,
            startMinutesOfDay = prefs[Keys.START_MINUTES] ?: TimerConstants.REST_DEFAULT_START_MINUTES,
            endMinutesOfDay = prefs[Keys.END_MINUTES] ?: TimerConstants.REST_DEFAULT_END_MINUTES,
            intervalMinutes = (prefs[Keys.INTERVAL_MINUTES] ?: TimerConstants.REST_DEFAULT_INTERVAL_MINUTES)
                .coerceIn(TimerConstants.REST_MIN_INTERVAL_MINUTES, TimerConstants.REST_MAX_INTERVAL_MINUTES),
            intensity = prefs[Keys.INTENSITY]?.let { name ->
                RestReminderIntensity.entries.firstOrNull { it.name == name }
            } ?: RestReminderIntensity.FULL_SCREEN_STRONG,
            highReliabilityEnabled = prefs[Keys.HIGH_RELIABILITY] ?: false,
            silenceUntilEpochMillis = prefs[Keys.SILENCE_UNTIL] ?: 0L,
        )
    }

    suspend fun setEnabled(enabled: Boolean) {
        context.restReminderDataStore.edit { it[Keys.ENABLED] = enabled }
    }

    suspend fun setStartMinutes(minutes: Int) {
        context.restReminderDataStore.edit { it[Keys.START_MINUTES] = minutes.coerceIn(0, 24 * 60 - 1) }
    }

    suspend fun setEndMinutes(minutes: Int) {
        context.restReminderDataStore.edit { it[Keys.END_MINUTES] = minutes.coerceIn(0, 24 * 60 - 1) }
    }

    suspend fun setIntervalMinutes(minutes: Int) {
        context.restReminderDataStore.edit {
            it[Keys.INTERVAL_MINUTES] = minutes.coerceIn(
                TimerConstants.REST_MIN_INTERVAL_MINUTES,
                TimerConstants.REST_MAX_INTERVAL_MINUTES,
            )
        }
    }

    suspend fun setIntensity(intensity: RestReminderIntensity) {
        context.restReminderDataStore.edit { it[Keys.INTENSITY] = intensity.name }
    }

    suspend fun setHighReliabilityEnabled(enabled: Boolean) {
        context.restReminderDataStore.edit { it[Keys.HIGH_RELIABILITY] = enabled }
    }

    suspend fun setSilenceUntil(epochMillis: Long) {
        context.restReminderDataStore.edit { it[Keys.SILENCE_UNTIL] = epochMillis.coerceAtLeast(0L) }
    }

    suspend fun clearSilence() {
        context.restReminderDataStore.edit { it[Keys.SILENCE_UNTIL] = 0L }
    }
}
