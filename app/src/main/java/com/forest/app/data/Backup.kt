package com.forest.app.data

import com.forest.app.domain.ReminderRules
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

data class BackupData(
    val events: List<EventEntity>,
    val tasks: List<TaskEntity>,
    val notes: List<NoteEntity>,
    val holidayPrefs: List<HolidayPrefEntity>,
    val settings: AppSettings
)

/** Reads and writes the whole app dataset as one versioned JSON file. */
object BackupCodec {
    const val FILE_VERSION = 1

    fun encode(data: BackupData): String {
        val root = JSONObject()
        root.put("app", "Forest")
        root.put("version", FILE_VERSION)
        root.put("exportedAt", Instant.now().toString())

        val events = JSONArray()
        data.events.forEach { event ->
            events.put(JSONObject().apply {
                put("id", event.id)
                put("title", event.title)
                put("note", event.note)
                put("allDay", event.allDay)
                put("startDate", event.startDate)
                event.startTime?.let { put("startTime", it) }
                event.endDate?.let { put("endDate", it) }
                event.endTime?.let { put("endTime", it) }
                put("repeatRule", event.repeatRule)
                put("notifyEnabled", event.notifyEnabled)
                put("offsets", event.offsets)
                put("reminderTime", event.reminderTime)
                put("color", event.color)
                put("createdAt", event.createdAt)
                put("updatedAt", event.updatedAt)
            })
        }
        root.put("events", events)

        val tasks = JSONArray()
        data.tasks.forEach { task ->
            tasks.put(JSONObject().apply {
                put("id", task.id)
                put("title", task.title)
                put("note", task.note)
                put("dueDate", task.dueDate)
                task.dueTime?.let { put("dueTime", it) }
                put("done", task.done)
                put("repeatRule", task.repeatRule)
                put("tag", task.tag)
                put("notifyEnabled", task.notifyEnabled)
                put("offsets", task.offsets)
                put("reminderTime", task.reminderTime)
                task.completedAt?.let { put("completedAt", it) }
                put("createdAt", task.createdAt)
                put("updatedAt", task.updatedAt)
            })
        }
        root.put("tasks", tasks)

        val notes = JSONArray()
        data.notes.forEach { note ->
            notes.put(JSONObject().apply {
                put("id", note.id)
                put("title", note.title)
                put("body", note.body)
                put("tag", note.tag)
                put("pinned", note.pinned)
                put("createdAt", note.createdAt)
                put("updatedAt", note.updatedAt)
            })
        }
        root.put("notes", notes)

        val holidayPrefs = JSONArray()
        data.holidayPrefs.forEach { pref ->
            holidayPrefs.put(JSONObject().apply {
                put("holidayId", pref.holidayId)
                put("notifyEnabled", pref.notifyEnabled)
                put("offsets", pref.offsets)
                put("reminderTime", pref.reminderTime)
            })
        }
        root.put("holidayPrefs", holidayPrefs)

        root.put("settings", JSONObject().apply {
            put("language", data.settings.language)
            put("theme", data.settings.theme)
            put("dynamicColor", data.settings.dynamicColor)
            put("accent", data.settings.accent)
            put("font", data.settings.font)
            put("weekStart", data.settings.weekStart)
            put("defaultOffsets", data.settings.defaultOffsets)
            put("defaultTime", data.settings.defaultTime)
        })
        return root.toString(2)
    }

    /** Parses a backup file. Throws IllegalArgumentException when the file is not a Forest backup. */
    fun decode(raw: String): BackupData {
        val root = runCatching { JSONObject(raw) }.getOrElse {
            throw IllegalArgumentException("Not a JSON file")
        }
        if (root.optString("app") != "Forest") throw IllegalArgumentException("Not a Forest backup")
        val version = root.optInt("version", 0)
        if (version < 1 || version > FILE_VERSION) throw IllegalArgumentException("Unsupported backup version")

        val now = System.currentTimeMillis()

        val events = mutableListOf<EventEntity>()
        val eventsArray = root.optJSONArray("events") ?: JSONArray()
        for (i in 0 until eventsArray.length()) {
            val obj = eventsArray.getJSONObject(i)
            val startDate = obj.getString("startDate")
            requireDate(startDate)
            val startTime = obj.optStringOrNull("startTime")?.let { requireTime(it) }
            val endDate = obj.optStringOrNull("endDate")?.also { requireDate(it) }
            val endTime = obj.optStringOrNull("endTime")?.let { requireTime(it) }
            events += EventEntity(
                id = obj.optLong("id", 0L),
                title = obj.optString("title"),
                note = obj.optString("note"),
                allDay = obj.optBoolean("allDay", true),
                startDate = startDate,
                startTime = startTime,
                endDate = endDate,
                endTime = endTime,
                repeatRule = com.forest.app.domain.RepeatRules.normalize(obj.optString("repeatRule")),
                notifyEnabled = obj.optBoolean("notifyEnabled", true),
                offsets = ReminderRules.encode(ReminderRules.decode(obj.optString("offsets", ReminderRules.DEFAULT_OFFSETS)))
                    .ifEmpty { ReminderRules.DEFAULT_OFFSETS },
                reminderTime = ReminderRules.formatTime(
                    ReminderRules.parseTime(obj.optString("reminderTime", ReminderRules.DEFAULT_TIME))
                ),
                color = com.forest.app.domain.EventColors.normalize(obj.optString("color", "")),
                createdAt = obj.optLong("createdAt", now),
                updatedAt = obj.optLong("updatedAt", now)
            )
        }

        val tasks = mutableListOf<TaskEntity>()
        val tasksArray = root.optJSONArray("tasks") ?: JSONArray()
        for (i in 0 until tasksArray.length()) {
            val obj = tasksArray.getJSONObject(i)
            val dueDate = obj.getString("dueDate")
            requireDate(dueDate)
            val dueTime = obj.optStringOrNull("dueTime")?.let { requireTime(it) }
            tasks += TaskEntity(
                id = obj.optLong("id", 0L),
                title = obj.optString("title"),
                note = obj.optString("note"),
                dueDate = dueDate,
                dueTime = dueTime,
                done = obj.optBoolean("done", false),
                repeatRule = com.forest.app.domain.RepeatRules.normalize(obj.optString("repeatRule")),
                tag = obj.optString("tag"),
                notifyEnabled = obj.optBoolean("notifyEnabled", true),
                offsets = ReminderRules.encode(ReminderRules.decode(obj.optString("offsets", "h0")))
                    .ifEmpty { "h0" },
                reminderTime = ReminderRules.formatTime(
                    ReminderRules.parseTime(obj.optString("reminderTime", ReminderRules.DEFAULT_TIME))
                ),
                completedAt = if (obj.has("completedAt") && !obj.isNull("completedAt")) {
                    obj.optLong("completedAt", now)
                } else null,
                createdAt = obj.optLong("createdAt", now),
                updatedAt = obj.optLong("updatedAt", now)
            )
        }

        val notes = mutableListOf<NoteEntity>()
        val notesArray = root.optJSONArray("notes") ?: JSONArray()
        for (i in 0 until notesArray.length()) {
            val obj = notesArray.getJSONObject(i)
            notes += NoteEntity(
                id = obj.optLong("id", 0L),
                title = obj.optString("title"),
                body = obj.optString("body"),
                tag = obj.optString("tag"),
                pinned = obj.optBoolean("pinned", false),
                createdAt = obj.optLong("createdAt", now),
                updatedAt = obj.optLong("updatedAt", now)
            )
        }

        val holidayPrefs = mutableListOf<HolidayPrefEntity>()
        val prefArray = root.optJSONArray("holidayPrefs") ?: JSONArray()
        for (i in 0 until prefArray.length()) {
            val obj = prefArray.getJSONObject(i)
            val holidayId = obj.getString("holidayId")
            if (com.forest.app.domain.Holidays.byId(holidayId) == null) continue
            holidayPrefs += HolidayPrefEntity(
                holidayId = holidayId,
                notifyEnabled = obj.optBoolean("notifyEnabled", true),
                offsets = ReminderRules.encode(ReminderRules.decode(obj.optString("offsets", ReminderRules.DEFAULT_OFFSETS)))
                    .ifEmpty { ReminderRules.DEFAULT_OFFSETS },
                reminderTime = ReminderRules.formatTime(
                    ReminderRules.parseTime(obj.optString("reminderTime", ReminderRules.DEFAULT_TIME))
                )
            )
        }

        val defaults = AppSettings()
        val settingsObj = root.optJSONObject("settings") ?: JSONObject()
        val language = settingsObj.optString("language", defaults.language)
            .takeIf { it == LocaleHelper.SYSTEM || it == LocaleHelper.ENGLISH || it == LocaleHelper.LITHUANIAN }
            ?: defaults.language
        val theme = settingsObj.optString("theme", defaults.theme)
            .takeIf { it == AppSettings.THEME_SYSTEM || it == AppSettings.THEME_LIGHT || it == AppSettings.THEME_DARK }
            ?: defaults.theme
        val cleanDefaultOffsets = ReminderRules.encode(
            ReminderRules.decode(settingsObj.optString("defaultOffsets", defaults.defaultOffsets))
        ).ifEmpty { defaults.defaultOffsets }
        val cleanDefaultTime = ReminderRules.formatTime(
            ReminderRules.parseTime(settingsObj.optString("defaultTime", defaults.defaultTime))
        )
        val accent = settingsObj.optString("accent", defaults.accent)
            .takeIf { it in AppSettings.ACCENTS } ?: defaults.accent
        val font = settingsObj.optString("font", defaults.font)
            .takeIf { it in AppSettings.FONTS } ?: defaults.font
        val weekStart = settingsObj.optString("weekStart", defaults.weekStart)
            .takeIf { it in AppSettings.WEEK_STARTS } ?: defaults.weekStart
        val settings = AppSettings(
            language = language,
            theme = theme,
            dynamicColor = settingsObj.optBoolean("dynamicColor", defaults.dynamicColor),
            accent = accent,
            font = font,
            weekStart = weekStart,
            defaultOffsets = cleanDefaultOffsets,
            defaultTime = cleanDefaultTime
        )

        return BackupData(events, tasks, notes, holidayPrefs, settings)
    }

    private fun JSONObject.optStringOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    private fun requireDate(value: String) {
        runCatching { java.time.LocalDate.parse(value) }.getOrElse {
            throw IllegalArgumentException("Bad date: $value")
        }
    }

    private fun requireTime(value: String): String {
        val parsed = runCatching { java.time.LocalTime.parse(value) }.getOrElse {
            throw IllegalArgumentException("Bad time: $value")
        }
        return com.forest.app.domain.ReminderRules.formatTime(parsed)
    }
}
