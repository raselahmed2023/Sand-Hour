package com.example.yourhour

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class BackupPayload(
    val schemaVersion: Int = BackupSerializer.CURRENT_SCHEMA_VERSION,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val dailyGoalHours: Long,
    val appLimits: Map<String, Long>,
    val customHabits: List<CustomHabit>,
    val habitEntries: Map<String, String>,
    val todos: List<TodoItem>,
    val moodEntries: List<MoodEntry>,
    val challenges: Map<String, ChallengeState>,
    val dailyHistory: List<DailyUsageSnapshot>,
    val settings: AppSettingsState
)

object BackupSerializer {

    const val CURRENT_SCHEMA_VERSION = 1
    private const val APP_ID = "SandHour"
    private const val LEGACY_APP_ID = "YourHour"

    fun toJson(payload: BackupPayload): String {
        val root = JSONObject().apply {
            put("app", APP_ID)
            put("schemaVersion", payload.schemaVersion)
            put("exportedAtEpochMs", payload.exportedAtEpochMs)
            put("dailyGoalHours", payload.dailyGoalHours)

            put("appLimits", JSONObject().apply {
                payload.appLimits.forEach { (pkg, min) -> put(pkg, min) }
            })

            put("customHabits", JSONArray(CustomHabitStore.serialize(payload.customHabits)))

            put("habitEntries", JSONObject().apply {
                payload.habitEntries.forEach { (k, v) -> put(k, v) }
            })

            put("todos", JSONArray().apply {
                payload.todos.forEach { todo ->
                    put(
                        JSONObject().apply {
                            put("id", todo.id)
                            put("title", todo.title)
                            put("reminderTime", todo.reminderTime)
                            put("isDone", todo.isDone)
                            put("requestCode", todo.requestCode)
                            put("reminderAtMillis", todo.reminderAtMillis)
                        }
                    )
                }
            })

            put("moodEntries", JSONArray(MoodManager.encodeEntries(payload.moodEntries)))
            put("challenges", JSONArray(ChallengeLogic.encodeStates(payload.challenges)))
            put("dailyHistory", JSONArray(DailyHistoryStore.encodeHistory(payload.dailyHistory)))

            put("settings", JSONObject().apply {
                put("mindfulPauseEnabled", payload.settings.mindfulPauseEnabled)
                put("floatingPillEnabled", payload.settings.floatingPillEnabled)
                put("prayerCityName", payload.settings.prayerCityName)
                put("prayerLatitude", payload.settings.prayerLatitude)
                put("prayerLongitude", payload.settings.prayerLongitude)
                put("prayerMethodName", payload.settings.prayerMethodName)
                put("prayerHanafiAsr", payload.settings.prayerHanafiAsr)
                put("prayerRemindersEnabled", payload.settings.prayerRemindersEnabled)
                put("bedtimeEnabled", payload.settings.bedtimeEnabled)
                put("bedtimeStartHour", payload.settings.bedtimeStartHour)
                put("bedtimeStartMinute", payload.settings.bedtimeStartMinute)
                put("bedtimeEndHour", payload.settings.bedtimeEndHour)
                put("bedtimeEndMinute", payload.settings.bedtimeEndMinute)
            })
        }
        return root.toString(2)
    }

    fun fromJsonValidated(rawJson: String): Result<BackupPayload> {
        return runCatching {
            require(rawJson.isNotBlank()) { "Backup file is empty." }
            val root = JSONObject(rawJson)

            val app = root.optString("app", "")
            require(app == APP_ID || app == LEGACY_APP_ID) { "Invalid backup file: unrecognized app identifier." }

            val version = root.optInt("schemaVersion", -1)
            require(version in 1..CURRENT_SCHEMA_VERSION) {
                "Unsupported backup schema version: $version."
            }

            require(root.has("dailyGoalHours")) { "Missing required field: dailyGoalHours." }
            val goalHours = root.getLong("dailyGoalHours")
            require(goalHours in 1L..10L) { "Invalid dailyGoalHours: $goalHours (expected 1..10)." }

            val limitsObj = root.optJSONObject("appLimits")
                ?: throw IllegalArgumentException("Missing or invalid appLimits section.")
            val limits = buildMap {
                val keys = limitsObj.keys()
                while (keys.hasNext()) {
                    val pkg = keys.next()
                    val mins = limitsObj.optLong(pkg, -1L)
                    require(mins > 0L) { "Invalid limit duration for $pkg." }
                    put(pkg, mins)
                }
            }

            val customHabitsArr = root.optJSONArray("customHabits")
                ?: throw IllegalArgumentException("Missing or invalid customHabits section.")
            // Repeated ids would crash the lists that use them as keys
            val customHabits = CustomHabitStore.deserialize(customHabitsArr.toString()).distinctBy { it.key }

            val habitEntriesObj = root.optJSONObject("habitEntries")
                ?: throw IllegalArgumentException("Missing or invalid habitEntries section.")
            val habitEntries = buildMap {
                val keys = habitEntriesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, habitEntriesObj.optString(k, ""))
                }
            }

            val todosArr = root.optJSONArray("todos")
                ?: throw IllegalArgumentException("Missing or invalid todos section.")
            val todos = buildList {
                for (i in 0 until todosArr.length()) {
                    val obj = todosArr.optJSONObject(i)
                        ?: throw IllegalArgumentException("Malformed todo entry at index $i.")
                    val id = obj.optString("id", "").trim()
                    val title = obj.optString("title", "").trim()
                    require(id.isNotBlank() && title.isNotBlank()) {
                        "Todo entry at index $i is missing id or title."
                    }
                    val rc = obj.optInt("requestCode", 0)
                    add(
                        TodoItem(
                            id = id,
                            title = title,
                            reminderTime = obj.optString("reminderTime", ""),
                            isDone = obj.optBoolean("isDone", false),
                            requestCode = if (rc > 0) rc else TodoItem.stableRequestCode(id),
                            reminderAtMillis = obj.optLong("reminderAtMillis", 0L)
                        )
                    )
                }
            }.distinctBy { it.id }

            val moodArr = root.optJSONArray("moodEntries")
                ?: throw IllegalArgumentException("Missing or invalid moodEntries section.")
            val moodEntries = MoodManager.decodeEntries(moodArr.toString())

            val challengesArr = root.optJSONArray("challenges")
                ?: throw IllegalArgumentException("Missing or invalid challenges section.")
            val challenges = ChallengeLogic.decodeStates(challengesArr.toString())

            val historyArr = root.optJSONArray("dailyHistory")
                ?: throw IllegalArgumentException("Missing or invalid dailyHistory section.")
            val dailyHistory = DailyHistoryStore.decodeHistory(historyArr.toString()).values.sortedBy { it.date }

            val settingsObj = root.optJSONObject("settings")
                ?: throw IllegalArgumentException("Missing or invalid settings section.")
            val lat = settingsObj.optDouble("prayerLatitude", 23.8103)
            val lon = settingsObj.optDouble("prayerLongitude", 90.4125)
            require(lat in -89.9..89.9 && lon in -180.0..180.0) {
                "Invalid prayer coordinates in backup settings."
            }
            val settings = AppSettingsState(
                mindfulPauseEnabled = settingsObj.optBoolean("mindfulPauseEnabled", false),
                floatingPillEnabled = settingsObj.optBoolean("floatingPillEnabled", false),
                prayerCityName = settingsObj.optString("prayerCityName", "Dhaka").ifBlank { "Dhaka" },
                prayerLatitude = lat,
                prayerLongitude = lon,
                prayerMethodName = PrayerCalculationMethod.fromName(
                    settingsObj.optString("prayerMethodName", "KARACHI")
                ).name,
                prayerHanafiAsr = settingsObj.optBoolean("prayerHanafiAsr", true),
                prayerRemindersEnabled = settingsObj.optBoolean("prayerRemindersEnabled", false),
                bedtimeEnabled = settingsObj.optBoolean("bedtimeEnabled", false),
                bedtimeStartHour = settingsObj.optInt("bedtimeStartHour", 23).coerceIn(0, 23),
                bedtimeStartMinute = settingsObj.optInt("bedtimeStartMinute", 0).coerceIn(0, 59),
                bedtimeEndHour = settingsObj.optInt("bedtimeEndHour", 6).coerceIn(0, 23),
                bedtimeEndMinute = settingsObj.optInt("bedtimeEndMinute", 0).coerceIn(0, 59)
            )

            BackupPayload(
                schemaVersion = version,
                exportedAtEpochMs = root.optLong("exportedAtEpochMs", System.currentTimeMillis()),
                dailyGoalHours = goalHours,
                appLimits = limits,
                customHabits = customHabits,
                habitEntries = habitEntries,
                todos = todos,
                moodEntries = moodEntries,
                challenges = challenges,
                dailyHistory = dailyHistory,
                settings = settings
            )
        }
    }
}

object CsvExporter {

    private val DATE_SUFFIX_REGEX = Regex("""_(\d{4}-\d{2}-\d{2})$""")

    fun buildStatsCsv(
        dailyHistory: List<DailyUsageSnapshot>,
        moodEntries: List<MoodEntry>,
        habitEntries: Map<String, String>
    ): String {
        val historyByDate = dailyHistory.associateBy { it.date }
        val moodsByDate = moodEntries.associateBy { it.date }

        val habitsDoneCountByDate = mutableMapOf<String, Int>()
        val prayersDoneCountByDate = mutableMapOf<String, Int>()
        habitEntries.forEach { (key, value) ->
            if (value == "done" && key.startsWith("habit_")) {
                val match = DATE_SUFFIX_REGEX.find(key) ?: return@forEach
                val date = match.groupValues[1]
                // "habit_prayer_<date>" is the custom "Prayer Check-in" habit, not one of the five prayers
                val entryKey = key.removePrefix("habit_").removeSuffix(match.value)
                if (entryKey.startsWith("prayer_")) {
                    prayersDoneCountByDate[date] = (prayersDoneCountByDate[date] ?: 0) + 1
                } else {
                    habitsDoneCountByDate[date] = (habitsDoneCountByDate[date] ?: 0) + 1
                }
            }
        }

        val allDates = (historyByDate.keys + moodsByDate.keys + habitsDoneCountByDate.keys + prayersDoneCountByDate.keys)
            .toSortedSet()

        val sb = StringBuilder()
        sb.appendLine("date,screen_time_minutes,screen_time_formatted,pickups,longest_break_minutes,mood,mood_note,habits_completed,prayers_completed")
        allDates.forEach { date ->
            val hist = historyByDate[date]
            val mood = moodsByDate[date]
            val screenMinutes = hist?.let { TimeUnit.MILLISECONDS.toMinutes(it.screenTimeMillis) } ?: 0L
            val screenFormatted = hist?.let { TimeMath.formatDuration(it.screenTimeMillis) } ?: "0m"
            val pickups = hist?.pickupCount ?: 0
            val breakMinutes = hist?.let { TimeUnit.MILLISECONDS.toMinutes(it.longestBreakMillis) } ?: 0L
            val moodLabel = mood?.mood?.label.orEmpty()
            val moodNote = mood?.note.orEmpty()
            val habitsDone = habitsDoneCountByDate[date] ?: 0
            val prayersDone = prayersDoneCountByDate[date] ?: 0

            sb.append(escapeCsv(date)).append(',')
            sb.append(screenMinutes).append(',')
            sb.append(escapeCsv(screenFormatted)).append(',')
            sb.append(pickups).append(',')
            sb.append(breakMinutes).append(',')
            sb.append(escapeCsv(moodLabel)).append(',')
            sb.append(escapeCsv(moodNote)).append(',')
            sb.append(habitsDone).append(',')
            sb.appendLine(prayersDone)
        }
        return sb.toString()
    }

    internal fun escapeCsv(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        if (!needsQuotes) return raw
        return "\"" + raw.replace("\"", "\"\"") + "\""
    }
}

class BackupRepository(private val context: Context) {

    suspend fun createBackupPayload(): BackupPayload = withContext(Dispatchers.IO) {
        val goalHours = GoalManager(context).dailyGoalFlow.first()
        val limits = AppLimitManager(context).getAllLimits()
        val customHabits = CustomHabitStore.load(context)
        val habitEntries = HabitManager(context).exportAllEntries()
        val todos = TodoManager(context).getTodosSnapshot()
        val moodEntries = MoodManager(context).getSnapshot()
        val challenges = ChallengeManager(context).getStatesSnapshot()
        val history = DailyHistoryStore(context).getHistorySnapshot().values.sortedBy { it.date }
        val settings = AppSettingsManager(context).getSnapshot()

        BackupPayload(
            dailyGoalHours = goalHours,
            appLimits = limits,
            customHabits = customHabits,
            habitEntries = habitEntries,
            todos = todos,
            moodEntries = moodEntries,
            challenges = challenges,
            dailyHistory = history,
            settings = settings
        )
    }

    suspend fun exportBackupToUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = createBackupPayload()
            val json = BackupSerializer.toJson(payload)
            writeTextToUri(uri, json)
            "Backup exported (${payload.customHabits.size} habits, ${payload.todos.size} tasks, ${payload.dailyHistory.size} history days)"
        }
    }

    suspend fun restoreBackupFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = readTextFromUri(uri)
            val payload = BackupSerializer.fromJsonValidated(raw).getOrThrow()

            // Cancel existing todo alarms before replacing
            val existingTodos = TodoManager(context).getTodosSnapshot()
            existingTodos.forEach { ReminderScheduler.cancelReminder(context, it.requestCode) }

            GoalManager(context).saveDailyGoal(payload.dailyGoalHours)
            AppLimitManager(context).replaceAllLimits(payload.appLimits)
            CustomHabitStore.save(context, payload.customHabits)
            HabitManager(context).replaceAllEntries(payload.habitEntries)
            TodoManager(context).replaceAllTodos(payload.todos)
            MoodManager(context).replaceAll(payload.moodEntries)
            ChallengeManager(context).replaceAll(payload.challenges)
            DailyHistoryStore(context).replaceAll(payload.dailyHistory)
            AppSettingsManager(context).replaceAll(payload.settings)

            // Reschedule pending todo alarms and prayer reminders
            ReminderScheduler.rescheduleAll(context, ReminderRefresh.BACKUP_RESTORED)
            PrayerReminderScheduler.scheduleNextPrayer(context, payload.settings)

            "Restored backup (${payload.customHabits.size} habits, ${payload.todos.size} tasks, ${payload.moodEntries.size} moods)"
        }
    }

    suspend fun exportCsvToUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val history = DailyHistoryStore(context).getHistorySnapshot().values.sortedBy { it.date }
            val moods = MoodManager(context).getSnapshot()
            val habitEntries = HabitManager(context).exportAllEntries()
            val csv = CsvExporter.buildStatsCsv(history, moods, habitEntries)
            writeTextToUri(uri, csv)
            "CSV exported (${history.size} day records)"
        }
    }

    private fun writeTextToUri(uri: Uri, content: String) {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: context.contentResolver.openOutputStream(uri)
            ?: throw IllegalStateException("Unable to open selected file for writing.")
        stream.use { out ->
            OutputStreamWriter(out, StandardCharsets.UTF_8).use { writer ->
                writer.write(content)
                writer.flush()
            }
        }
    }

    private fun readTextFromUri(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected backup file.")
        return stream.use { input ->
            BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).use { reader ->
                val text = StringBuilder()
                val buffer = CharArray(8 * 1024)
                while (true) {
                    val read = reader.read(buffer)
                    if (read < 0) break
                    text.append(buffer, 0, read)
                    require(text.length <= MAX_BACKUP_CHARS) { "File is too large to be a Sand Hour backup." }
                }
                text.toString()
            }
        }
    }

    private companion object {
        /** Real backups are well under 1 MB; the picker accepts any file, so refuse huge ones. */
        const val MAX_BACKUP_CHARS = 10_000_000
    }
}
