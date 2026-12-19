package com.example.yourhour

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.limitDataStore by preferencesDataStore(name = "limits")

class AppLimitManager(private val context: Context) {

    companion object {
        private const val PREFIX = "limit_"
    }

    val allLimitsFlow: Flow<Map<String, Long>> = context.limitDataStore.data.map { preferences ->
        buildMap {
            preferences.asMap().forEach { (key, value) ->
                if (key.name.startsWith(PREFIX) && value is Long && value > 0L) {
                    put(key.name.removePrefix(PREFIX), value)
                }
            }
        }
    }

    fun getLimitFlow(packageName: String): Flow<Long> {
        val key = longPreferencesKey("$PREFIX$packageName")
        return context.limitDataStore.data.map { preferences ->
            preferences[key] ?: 0L
        }
    }

    suspend fun getAllLimits(): Map<String, Long> = allLimitsFlow.first()

    suspend fun saveLimit(packageName: String, minutes: Long) {
        val key = longPreferencesKey("$PREFIX$packageName")
        context.limitDataStore.edit { preferences ->
            if (minutes > 0L) {
                preferences[key] = minutes
            } else {
                preferences.remove(key)
            }
        }
    }

    suspend fun clearLimit(packageName: String) {
        val key = longPreferencesKey("$PREFIX$packageName")
        context.limitDataStore.edit { preferences ->
            preferences.remove(key)
        }
    }

    suspend fun replaceAllLimits(limits: Map<String, Long>) {
        context.limitDataStore.edit { preferences ->
            preferences.clear()
            limits.forEach { (pkg, minutes) ->
                if (pkg.isNotBlank() && minutes > 0L) {
                    preferences[longPreferencesKey("$PREFIX$pkg")] = minutes
                }
            }
        }
    }
}
