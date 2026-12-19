package com.forest.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.forest.app.domain.ReminderSpec
import com.forest.app.domain.RepeatRules
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String = "",
    val allDay: Boolean = true,
    val startDate: String,
    val startTime: String? = null,
    val endDate: String? = null,
    val endTime: String? = null,
    @ColumnInfo(defaultValue = "none") val repeatRule: String = RepeatRules.NONE,
    val notifyEnabled: Boolean = true,
    val offsets: String = "d3,d1",
    val reminderTime: String = "09:00",
    @ColumnInfo(defaultValue = "") val color: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun start(): LocalDate = LocalDate.parse(startDate)
    fun startLocalTime(): LocalTime? = startTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    fun end(): LocalDate = endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: start()
    fun endLocalTime(): LocalTime? = endTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    fun spans(date: LocalDate): Boolean =
        RepeatRules.spansOn(start(), RepeatRules.normalize(repeatRule), end(), date)
    fun reminderSpec(): ReminderSpec = ReminderSpec(notifyEnabled, offsets, reminderTime)
}

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val note: String = "",
    val dueDate: String,
    val dueTime: String? = null,
    val done: Boolean = false,
    @ColumnInfo(defaultValue = "none") val repeatRule: String = RepeatRules.NONE,
    @ColumnInfo(defaultValue = "") val tag: String = "",
    val notifyEnabled: Boolean = true,
    val offsets: String = "h0",
    val reminderTime: String = "09:00",
    val completedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun due(): LocalDate = LocalDate.parse(dueDate)
    fun dueLocalTime(): LocalTime? = dueTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    fun reminderSpec(): ReminderSpec = ReminderSpec(notifyEnabled, offsets, reminderTime)
}

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val body: String = "",
    @ColumnInfo(defaultValue = "") val tag: String = "",
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "holiday_prefs")
data class HolidayPrefEntity(
    @PrimaryKey val holidayId: String,
    val notifyEnabled: Boolean,
    val offsets: String,
    val reminderTime: String
) {
    fun reminderSpec(): ReminderSpec = ReminderSpec(notifyEnabled, offsets, reminderTime)
}
