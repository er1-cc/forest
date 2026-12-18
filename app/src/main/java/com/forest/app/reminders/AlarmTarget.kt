package com.forest.app.reminders

import java.time.LocalDate

sealed interface AlarmTarget {
    val token: String
    fun encode(): String

    data class Event(val id: Long, override val token: String) : AlarmTarget {
        override fun encode(): String = "e|$id|$token"
    }

    data class Task(val id: Long, override val token: String) : AlarmTarget {
        override fun encode(): String = "t|$id|$token"
    }

    data class Holiday(val holidayId: String, val date: LocalDate, override val token: String) : AlarmTarget {
        override fun encode(): String = "h|$holidayId|$date|$token"
    }

    companion object {
        fun parse(raw: String): AlarmTarget? {
            val parts = raw.split('|')
            return when (parts.firstOrNull()) {
                "e" -> {
                    if (parts.size != 3) null else {
                        val id = parts[1].toLongOrNull() ?: return null
                        Event(id, parts[2])
                    }
                }
                "t" -> {
                    if (parts.size != 3) null else {
                        val id = parts[1].toLongOrNull() ?: return null
                        Task(id, parts[2])
                    }
                }
                "h" -> {
                    if (parts.size != 4) null else {
                        val date = runCatching { LocalDate.parse(parts[2]) }.getOrNull() ?: return null
                        Holiday(parts[1], date, parts[3])
                    }
                }
                else -> null
            }
        }
    }
}

object AlarmStore {
    private const val PREFS = "forest_alarms"
    private const val KEY_KEYS = "scheduled_keys"

    fun keys(context: android.content.Context): Set<String> =
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .getStringSet(KEY_KEYS, emptySet())?.toSet() ?: emptySet()

    fun add(context: android.content.Context, key: String) {
        val prefs = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        val next = prefs.getStringSet(KEY_KEYS, emptySet()).orEmpty().toMutableSet()
        next += key
        prefs.edit().putStringSet(KEY_KEYS, next).apply()
    }

    fun remove(context: android.content.Context, key: String) {
        val prefs = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        val next = prefs.getStringSet(KEY_KEYS, emptySet()).orEmpty().toMutableSet()
        next -= key
        prefs.edit().putStringSet(KEY_KEYS, next).apply()
    }

    fun clear(context: android.content.Context) {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
            .edit().remove(KEY_KEYS).apply()
    }
}
