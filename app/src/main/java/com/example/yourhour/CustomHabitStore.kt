package com.example.yourhour

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class CustomHabit(
    val emoji: String,
    val name: String,
    val key: String
)

object CustomHabitStore {

    private const val PREF_NAME = "custom_habits_prefs"
    private const val KEY_HABITS = "habit_list_json"
    private const val KEY_INITIALIZED = "habits_initialized"
    private const val LEGACY_KEY_HABITS = "habit_list"

    fun serialize(habits: List<CustomHabit>): String {
        val array = JSONArray()
        habits.forEach { habit ->
            array.put(
                JSONObject().apply {
                    put("emoji", habit.emoji)
                    put("name", habit.name)
                    put("key", habit.key)
                }
            )
        }
        return array.toString()
    }

    fun deserialize(rawJson: String?): List<CustomHabit> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(rawJson)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val emoji = obj.optString("emoji", "⭐")
                    val name = obj.optString("name", "").trim()
                    val key = obj.optString("key", "").trim()
                    if (name.isNotEmpty() && key.isNotEmpty()) {
                        add(CustomHabit(emoji = emoji, name = name, key = key))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun deserializeLegacy(rawLegacy: String?): List<CustomHabit> {
        if (rawLegacy.isNullOrBlank()) return emptyList()
        return rawLegacy.lines().mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size == 3 && parts[1].isNotBlank() && parts[2].isNotBlank()) {
                CustomHabit(emoji = parts[0], name = parts[1].trim(), key = parts[2].trim())
            } else {
                null
            }
        }
    }

    fun save(context: Context, habits: List<CustomHabit>) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_HABITS, serialize(habits))
            .putBoolean(KEY_INITIALIZED, true)
            .remove(LEGACY_KEY_HABITS)
            .apply()
    }

    fun load(context: Context): List<CustomHabit> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val initialized = prefs.getBoolean(KEY_INITIALIZED, false)

        val jsonRaw = prefs.getString(KEY_HABITS, null)
        if (jsonRaw != null) {
            return deserialize(jsonRaw)
        }

        // Migrate legacy pipe-delimited storage once if present
        val legacyRaw = prefs.getString(LEGACY_KEY_HABITS, null)
        if (legacyRaw != null) {
            val migrated = if (legacyRaw.isBlank() && !initialized) defaultHabits() else deserializeLegacy(legacyRaw)
            save(context, migrated)
            return migrated
        }

        if (initialized) {
            return emptyList()
        }

        val defaults = defaultHabits()
        save(context, defaults)
        return defaults
    }

    fun defaultHabits(): List<CustomHabit> = listOf(
        CustomHabit("🕌", "Prayer Check-in", "prayer"),
        CustomHabit("🚶", "Walk", "walk"),
        CustomHabit("📖", "Read", "read"),
        CustomHabit("💻", "Code", "code"),
        CustomHabit("📝", "Journal", "journal")
    )
}
