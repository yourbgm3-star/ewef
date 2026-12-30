package com.example.data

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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.emeDataStore: DataStore<Preferences> by preferencesDataStore(name = "eme_settings")

class SettingsStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val QUIET_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_HOUR = intPreferencesKey("quiet_start_hour")
        val QUIET_START_MINUTE = intPreferencesKey("quiet_start_minute")
        val QUIET_END_HOUR = intPreferencesKey("quiet_end_hour")
        val QUIET_END_MINUTE = intPreferencesKey("quiet_end_minute")
        val SILENT_DURING_CLASS = booleanPreferencesKey("silent_during_class")
        val SELECTED_RINGTONE = stringPreferencesKey("selected_ringtone")
        val LAST_TEST_TIMESTAMP = longPreferencesKey("last_test_timestamp")
        val LAST_TEST_DURATION_MS = longPreferencesKey("last_test_duration_ms")
        val LAST_TEST_SUCCESS = booleanPreferencesKey("last_test_success")
        val LAST_TEST_MODE = stringPreferencesKey("last_test_mode")

        // Focus Mode preferences
        val FOCUS_PRESET = stringPreferencesKey("focus_preset")
        val FOCUS_CUSTOM_MINUTES = intPreferencesKey("focus_custom_minutes")
        val FOCUS_CUSTOM_BREAK = intPreferencesKey("focus_custom_break")
        val FOCUS_REDUCE_DISTRACTIONS = booleanPreferencesKey("focus_reduce_distractions")
        val FOCUS_DAILY_GOAL = intPreferencesKey("focus_daily_goal")

        // Reminder Reliability Diagnostics
        val LAST_RECOVERY_TIMESTAMP = longPreferencesKey("last_recovery_timestamp")
        val LAST_RECOVERY_REASON = stringPreferencesKey("last_recovery_reason")
        val LAST_RECOVERY_RESTORED = intPreferencesKey("last_recovery_restored")
        val LAST_RECOVERY_ERRORS = intPreferencesKey("last_recovery_errors")
        val LAST_DELIVERY_TIMESTAMP = longPreferencesKey("last_delivery_timestamp")
        val LAST_DELIVERY_TITLE = stringPreferencesKey("last_delivery_title")
        val LAST_DELIVERY_STATUS = stringPreferencesKey("last_delivery_status")
        val LAST_SCHEDULING_ERROR = stringPreferencesKey("last_scheduling_error")
    }

    val settingsFlow: Flow<AppSettings> = context.emeDataStore.data.map { prefs ->
        AppSettings(
            themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE]),
            quietHoursEnabled = prefs[Keys.QUIET_ENABLED] ?: true,
            quietStartHour = prefs[Keys.QUIET_START_HOUR] ?: 23,
            quietStartMinute = prefs[Keys.QUIET_START_MINUTE] ?: 0,
            quietEndHour = prefs[Keys.QUIET_END_HOUR] ?: 6,
            quietEndMinute = prefs[Keys.QUIET_END_MINUTE] ?: 30,
            silentDuringClass = prefs[Keys.SILENT_DURING_CLASS] ?: false,
            selectedRingtone = RingtoneOption.fromId(prefs[Keys.SELECTED_RINGTONE]),
            lastTestTimestamp = prefs[Keys.LAST_TEST_TIMESTAMP],
            lastTestDurationMs = prefs[Keys.LAST_TEST_DURATION_MS] ?: 0L,
            lastTestSuccess = prefs[Keys.LAST_TEST_SUCCESS] ?: false,
            lastTestMode = prefs[Keys.LAST_TEST_MODE] ?: "",
            lastRecoveryTimestamp = prefs[Keys.LAST_RECOVERY_TIMESTAMP],
            lastRecoveryReason = prefs[Keys.LAST_RECOVERY_REASON] ?: "",
            lastRecoveryRestoredCount = prefs[Keys.LAST_RECOVERY_RESTORED] ?: 0,
            lastRecoveryErrorCount = prefs[Keys.LAST_RECOVERY_ERRORS] ?: 0,
            lastDeliveryTimestamp = prefs[Keys.LAST_DELIVERY_TIMESTAMP],
            lastDeliveryTitle = prefs[Keys.LAST_DELIVERY_TITLE] ?: "",
            lastDeliveryStatus = prefs[Keys.LAST_DELIVERY_STATUS] ?: "",
            lastSchedulingError = prefs[Keys.LAST_SCHEDULING_ERROR] ?: ""
        )
    }

    val focusPreferencesFlow: Flow<FocusPreferences> = context.emeDataStore.data.map { prefs ->
        FocusPreferences(
            selectedPreset = FocusPreset.fromId(prefs[Keys.FOCUS_PRESET]),
            customFocusMinutes = prefs[Keys.FOCUS_CUSTOM_MINUTES] ?: 40,
            customBreakMinutes = prefs[Keys.FOCUS_CUSTOM_BREAK] ?: 8,
            reduceDistractions = prefs[Keys.FOCUS_REDUCE_DISTRACTIONS] ?: true,
            dailyGoalMinutes = prefs[Keys.FOCUS_DAILY_GOAL] ?: 120
        )
    }

    suspend fun getSettingsOnce(): AppSettings = settingsFlow.first()

    suspend fun getFocusPreferencesOnce(): FocusPreferences = focusPreferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.emeDataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        context.emeDataStore.edit { it[Keys.QUIET_ENABLED] = enabled }
    }

    suspend fun setQuietRange(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int) {
        context.emeDataStore.edit {
            it[Keys.QUIET_START_HOUR] = startHour
            it[Keys.QUIET_START_MINUTE] = startMinute
            it[Keys.QUIET_END_HOUR] = endHour
            it[Keys.QUIET_END_MINUTE] = endMinute
        }
    }

    suspend fun setSilentDuringClass(enabled: Boolean) {
        context.emeDataStore.edit { it[Keys.SILENT_DURING_CLASS] = enabled }
    }

    suspend fun setSelectedRingtone(ringtone: RingtoneOption) {
        context.emeDataStore.edit { it[Keys.SELECTED_RINGTONE] = ringtone.id }
    }

    suspend fun saveTestSignalResult(timestamp: Long, durationMs: Long, success: Boolean, mode: String) {
        context.emeDataStore.edit {
            it[Keys.LAST_TEST_TIMESTAMP] = timestamp
            it[Keys.LAST_TEST_DURATION_MS] = durationMs
            it[Keys.LAST_TEST_SUCCESS] = success
            it[Keys.LAST_TEST_MODE] = mode
        }
    }

    suspend fun setFocusPreset(preset: FocusPreset) {
        context.emeDataStore.edit { it[Keys.FOCUS_PRESET] = preset.id }
    }

    suspend fun setCustomFocusDurations(focusMinutes: Int, breakMinutes: Int, dailyGoalMinutes: Int) {
        context.emeDataStore.edit {
            it[Keys.FOCUS_PRESET] = FocusPreset.CUSTOM.id
            it[Keys.FOCUS_CUSTOM_MINUTES] = focusMinutes.coerceIn(5, 180)
            it[Keys.FOCUS_CUSTOM_BREAK] = breakMinutes.coerceIn(1, 60)
            it[Keys.FOCUS_DAILY_GOAL] = dailyGoalMinutes.coerceIn(15, 600)
        }
    }

    suspend fun setReduceDistractions(enabled: Boolean) {
        context.emeDataStore.edit { it[Keys.FOCUS_REDUCE_DISTRACTIONS] = enabled }
    }

    suspend fun saveRecoveryLog(timestamp: Long, reason: String, restoredCount: Int, errorCount: Int) {
        context.emeDataStore.edit {
            it[Keys.LAST_RECOVERY_TIMESTAMP] = timestamp
            it[Keys.LAST_RECOVERY_REASON] = reason
            it[Keys.LAST_RECOVERY_RESTORED] = restoredCount
            it[Keys.LAST_RECOVERY_ERRORS] = errorCount
        }
    }

    suspend fun saveDeliveryLog(timestamp: Long, title: String, status: String) {
        context.emeDataStore.edit {
            it[Keys.LAST_DELIVERY_TIMESTAMP] = timestamp
            it[Keys.LAST_DELIVERY_TITLE] = title
            it[Keys.LAST_DELIVERY_STATUS] = status
        }
    }

    suspend fun saveLastSchedulingError(error: String) {
        context.emeDataStore.edit {
            it[Keys.LAST_SCHEDULING_ERROR] = error
        }
    }
}
