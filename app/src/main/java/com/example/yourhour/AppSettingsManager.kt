package com.example.yourhour

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.TimeZone

private val Context.appSettingsDataStore by preferencesDataStore(name = "app_settings")

data class AppSettingsState(
    val mindfulPauseEnabled: Boolean = false,
    val floatingPillEnabled: Boolean = false,
    // Phase 3 fields prepared cleanly with safe offline defaults
    val prayerCityName: String = "Dhaka",
    val prayerLatitude: Double = 23.8103,
    val prayerLongitude: Double = 90.4125,
    val prayerMethodName: String = "KARACHI",
    val prayerHanafiAsr: Boolean = true,
    val prayerRemindersEnabled: Boolean = false,
    val bedtimeEnabled: Boolean = false,
    val bedtimeStartHour: Int = 23,
    val bedtimeStartMinute: Int = 0,
    val bedtimeEndHour: Int = 6,
    val bedtimeEndMinute: Int = 0,
    /** False while the prayer city is only a guess from the phone's time zone. */
    val prayerCityChosen: Boolean = true
)

class AppSettingsManager(private val context: Context) {

    companion object {
        val KEY_MINDFUL_PAUSE = booleanPreferencesKey("mindful_pause_enabled")
        val KEY_FLOATING_PILL = booleanPreferencesKey("floating_pill_enabled")
        val KEY_PRAYER_CITY = stringPreferencesKey("prayer_city")
        val KEY_PRAYER_LAT = doublePreferencesKey("prayer_lat")
        val KEY_PRAYER_LON = doublePreferencesKey("prayer_lon")
        val KEY_PRAYER_METHOD = stringPreferencesKey("prayer_method")
        val KEY_PRAYER_HANAFI = booleanPreferencesKey("prayer_hanafi_asr")
        val KEY_PRAYER_REMINDERS = booleanPreferencesKey("prayer_reminders_enabled")
        val KEY_BEDTIME_ENABLED = booleanPreferencesKey("bedtime_enabled")
        val KEY_BEDTIME_START_H = intPreferencesKey("bedtime_start_hour")
        val KEY_BEDTIME_START_M = intPreferencesKey("bedtime_start_minute")
        val KEY_BEDTIME_END_H = intPreferencesKey("bedtime_end_hour")
        val KEY_BEDTIME_END_M = intPreferencesKey("bedtime_end_minute")

        /** [timeZoneId] only matters until the owner saves a prayer city: it picks the starting one. */
        fun fromPreferences(prefs: Preferences, timeZoneId: String): AppSettingsState {
            val startCity = OfflinePrayerCities.forTimeZone(timeZoneId)
            return AppSettingsState(
                mindfulPauseEnabled = prefs[KEY_MINDFUL_PAUSE] ?: false,
                floatingPillEnabled = prefs[KEY_FLOATING_PILL] ?: false,
                prayerCityName = prefs[KEY_PRAYER_CITY] ?: startCity.name,
                prayerLatitude = prefs[KEY_PRAYER_LAT] ?: startCity.latitude,
                prayerLongitude = prefs[KEY_PRAYER_LON] ?: startCity.longitude,
                prayerMethodName = prefs[KEY_PRAYER_METHOD] ?: startCity.defaultMethod.name,
                prayerHanafiAsr = prefs[KEY_PRAYER_HANAFI] ?: startCity.defaultHanafi,
                prayerRemindersEnabled = prefs[KEY_PRAYER_REMINDERS] ?: false,
                bedtimeEnabled = prefs[KEY_BEDTIME_ENABLED] ?: false,
                bedtimeStartHour = (prefs[KEY_BEDTIME_START_H] ?: 23).coerceIn(0, 23),
                bedtimeStartMinute = (prefs[KEY_BEDTIME_START_M] ?: 0).coerceIn(0, 59),
                bedtimeEndHour = (prefs[KEY_BEDTIME_END_H] ?: 6).coerceIn(0, 23),
                bedtimeEndMinute = (prefs[KEY_BEDTIME_END_M] ?: 0).coerceIn(0, 59),
                prayerCityChosen = KEY_PRAYER_CITY in prefs
            )
        }
    }

    val settingsFlow: Flow<AppSettingsState> = context.appSettingsDataStore.data.map { prefs ->
        fromPreferences(prefs, TimeZone.getDefault().id)
    }

    suspend fun getSnapshot(): AppSettingsState = settingsFlow.first()

    suspend fun setMindfulPauseEnabled(enabled: Boolean) {
        context.appSettingsDataStore.edit { it[KEY_MINDFUL_PAUSE] = enabled }
    }

    suspend fun setFloatingPillEnabled(enabled: Boolean) {
        context.appSettingsDataStore.edit { it[KEY_FLOATING_PILL] = enabled }
    }

    suspend fun updatePrayerSettings(
        cityName: String,
        latitude: Double,
        longitude: Double,
        methodName: String,
        hanafiAsr: Boolean,
        remindersEnabled: Boolean
    ) {
        context.appSettingsDataStore.edit { prefs ->
            prefs[KEY_PRAYER_CITY] = cityName.trim().ifBlank { "Custom" }
            prefs[KEY_PRAYER_LAT] = latitude.coerceIn(-89.9, 89.9)
            prefs[KEY_PRAYER_LON] = longitude.coerceIn(-180.0, 180.0)
            prefs[KEY_PRAYER_METHOD] = methodName
            prefs[KEY_PRAYER_HANAFI] = hanafiAsr
            prefs[KEY_PRAYER_REMINDERS] = remindersEnabled
        }
    }

    suspend fun updateBedtimeSettings(
        enabled: Boolean,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int
    ) {
        context.appSettingsDataStore.edit { prefs ->
            prefs[KEY_BEDTIME_ENABLED] = enabled
            prefs[KEY_BEDTIME_START_H] = startHour.coerceIn(0, 23)
            prefs[KEY_BEDTIME_START_M] = startMinute.coerceIn(0, 59)
            prefs[KEY_BEDTIME_END_H] = endHour.coerceIn(0, 23)
            prefs[KEY_BEDTIME_END_M] = endMinute.coerceIn(0, 59)
        }
    }

    suspend fun replaceAll(state: AppSettingsState) {
        context.appSettingsDataStore.edit { prefs ->
            prefs[KEY_MINDFUL_PAUSE] = state.mindfulPauseEnabled
            prefs[KEY_FLOATING_PILL] = state.floatingPillEnabled
            prefs[KEY_PRAYER_CITY] = state.prayerCityName
            prefs[KEY_PRAYER_LAT] = state.prayerLatitude
            prefs[KEY_PRAYER_LON] = state.prayerLongitude
            prefs[KEY_PRAYER_METHOD] = state.prayerMethodName
            prefs[KEY_PRAYER_HANAFI] = state.prayerHanafiAsr
            prefs[KEY_PRAYER_REMINDERS] = state.prayerRemindersEnabled
            prefs[KEY_BEDTIME_ENABLED] = state.bedtimeEnabled
            prefs[KEY_BEDTIME_START_H] = state.bedtimeStartHour.coerceIn(0, 23)
            prefs[KEY_BEDTIME_START_M] = state.bedtimeStartMinute.coerceIn(0, 59)
            prefs[KEY_BEDTIME_END_H] = state.bedtimeEndHour.coerceIn(0, 23)
            prefs[KEY_BEDTIME_END_M] = state.bedtimeEndMinute.coerceIn(0, 59)
        }
    }
}
