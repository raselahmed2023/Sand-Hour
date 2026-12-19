package com.example.yourhour

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

data class TodoItem(
    val id: String,
    val title: String,
    val reminderTime: String,
    val isDone: Boolean = false,
    val requestCode: Int = stableRequestCode(id)
) {
    companion object {
        fun stableRequestCode(id: String): Int {
            return (id.hashCode() and 0x7FFFFFFF).let { if (it == 0) 1 else it }
        }
    }
}

private val Context.todoDataStore by preferencesDataStore(name = "todos")

class TodoManager(private val context: Context) {

    private val todoKey = stringPreferencesKey("todos")

    companion object {
        private val seq = AtomicInteger(0)
    }

    val todosFlow: Flow<List<TodoItem>> = context.todoDataStore.data.map { preferences ->
        val json = preferences[todoKey] ?: "[]"
        parseTodos(json)
    }

    suspend fun getTodosSnapshot(): List<TodoItem> = todosFlow.first()

    suspend fun addTodo(title: String, reminderTime: String): TodoItem {
        val now = System.currentTimeMillis()
        val id = "${now}_${seq.incrementAndGet()}"
        val requestCode = ((now and 0x0FFFFFFFL).toInt() xor seq.get()) and 0x7FFFFFFF
        val item = TodoItem(
            id = id,
            title = title,
            reminderTime = reminderTime,
            isDone = false,
            requestCode = if (requestCode == 0) 1 else requestCode
        )
        context.todoDataStore.edit { preferences ->
            val json = preferences[todoKey] ?: "[]"
            val array = parseJsonArraySafe(json)
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("reminderTime", item.reminderTime)
                    put("isDone", item.isDone)
                    put("requestCode", item.requestCode)
                }
            )
            preferences[todoKey] = array.toString()
        }
        return item
    }

    suspend fun setDone(id: String, done: Boolean): TodoItem? {
        var updatedItem: TodoItem? = null
        context.todoDataStore.edit { preferences ->
            val json = preferences[todoKey] ?: "[]"
            val array = parseJsonArraySafe(json)
            val newArray = JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                if (obj.optString("id") == id) {
                    obj.put("isDone", done)
                    updatedItem = jsonToTodo(obj)
                }
                newArray.put(obj)
            }
            preferences[todoKey] = newArray.toString()
        }
        return updatedItem
    }

    suspend fun deleteTodo(id: String): TodoItem? {
        var removedItem: TodoItem? = null
        context.todoDataStore.edit { preferences ->
            val json = preferences[todoKey] ?: "[]"
            val array = parseJsonArraySafe(json)
            val newArray = JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                if (obj.optString("id") == id) {
                    removedItem = jsonToTodo(obj)
                } else {
                    newArray.put(obj)
                }
            }
            preferences[todoKey] = newArray.toString()
        }
        return removedItem
    }

    suspend fun replaceAllTodos(items: List<TodoItem>) {
        context.todoDataStore.edit { preferences ->
            val array = JSONArray()
            items.forEach { item ->
                if (item.id.isNotBlank() && item.title.isNotBlank()) {
                    array.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("title", item.title)
                            put("reminderTime", item.reminderTime)
                            put("isDone", item.isDone)
                            put("requestCode", item.requestCode)
                        }
                    )
                }
            }
            preferences[todoKey] = array.toString()
        }
    }

    private fun parseJsonArraySafe(json: String): JSONArray {
        return try {
            JSONArray(json)
        } catch (_: Exception) {
            JSONArray()
        }
    }

    private fun jsonToTodo(obj: JSONObject): TodoItem {
        val id = obj.optString("id", "")
        val rc = obj.optInt("requestCode", 0)
        return TodoItem(
            id = id,
            title = obj.optString("title", ""),
            reminderTime = obj.optString("reminderTime", ""),
            isDone = obj.optBoolean("isDone", false),
            requestCode = if (rc > 0) rc else TodoItem.stableRequestCode(id)
        )
    }

    private fun parseTodos(json: String): List<TodoItem> {
        return try {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val item = jsonToTodo(obj)
                    if (item.id.isNotBlank() && item.title.isNotBlank()) {
                        add(item)
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
