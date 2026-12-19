package com.forest.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.forest.app.data.AppSettings
import com.forest.app.data.BackupCodec
import com.forest.app.data.BackupData
import com.forest.app.data.EventEntity
import com.forest.app.data.HolidayPrefEntity
import com.forest.app.data.LocaleHelper
import com.forest.app.data.NoteEntity
import com.forest.app.data.TaskEntity
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.RepeatRules
import com.forest.app.reminders.ReminderScheduler
import com.forest.app.widgets.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ForestApp
    private val container = app.container
    private val db = container.database

    val events: StateFlow<List<EventEntity>?> = db.eventDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val tasks: StateFlow<List<TaskEntity>?> = db.taskDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val notes: StateFlow<List<NoteEntity>> = db.noteDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val holidayPrefs: StateFlow<Map<String, HolidayPrefEntity>> = db.holidayPrefDao().observeAll()
        .map { list -> list.associateBy { it.holidayId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val settings: StateFlow<AppSettings> = container.settings.flow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    private suspend fun refreshEverything() {
        ReminderScheduler.refreshAll(app)
    }

    fun saveEvent(event: EventEntity) = io {
        val now = System.currentTimeMillis()
        if (event.id == 0L) {
            db.eventDao().insert(event.copy(createdAt = now, updatedAt = now))
        } else {
            db.eventDao().update(event.copy(updatedAt = now))
        }
        refreshEverything()
    }

    fun deleteEvent(event: EventEntity) = io {
        db.eventDao().delete(event)
        refreshEverything()
    }

    fun saveTask(task: TaskEntity) = io {
        val now = System.currentTimeMillis()
        if (task.id == 0L) {
            db.taskDao().insert(
                task.copy(
                    createdAt = now,
                    updatedAt = now,
                    completedAt = if (task.done) now else null
                )
            )
        } else {
            db.taskDao().update(task.copy(updatedAt = now))
        }
        refreshEverything()
    }

    fun deleteTask(task: TaskEntity) = io {
        db.taskDao().delete(task)
        refreshEverything()
    }

    fun setTaskDone(task: TaskEntity, done: Boolean) = io {
        val now = System.currentTimeMillis()
        val rule = RepeatRules.normalize(task.repeatRule)
        if (done && rule != RepeatRules.NONE) {
            val next = RepeatRules.advanceTaskDate(task.due(), rule, LocalDate.now())
            db.taskDao().update(
                task.copy(
                    dueDate = next.toString(),
                    done = false,
                    completedAt = null,
                    updatedAt = now
                )
            )
        } else {
            db.taskDao().update(
                task.copy(
                    done = done,
                    completedAt = if (done) now else null,
                    updatedAt = now
                )
            )
        }
        refreshEverything()
    }

    fun createNote(onCreated: (Long) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = db.noteDao().insert(NoteEntity())
            withContext(Dispatchers.Main) { onCreated(id) }
        }
    }

    fun saveNote(id: Long, title: String, body: String, pinned: Boolean, tag: String = "") = io {
        val existing = db.noteDao().getById(id) ?: return@io
        val cleanTag = tag.trim()
        if (existing.title == title && existing.body == body && existing.pinned == pinned && existing.tag == cleanTag) return@io
        db.noteDao().update(
            existing.copy(
                title = title,
                body = body,
                tag = cleanTag,
                pinned = pinned,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun setNotePinned(id: Long, pinned: Boolean) = io {
        val existing = db.noteDao().getById(id) ?: return@io
        if (existing.pinned == pinned) return@io
        db.noteDao().update(existing.copy(pinned = pinned, updatedAt = System.currentTimeMillis()))
    }

    fun deleteNote(id: Long) = io {
        db.noteDao().deleteById(id)
    }

    fun saveHolidayPref(holidayId: String, enabled: Boolean, offsets: String, reminderTime: String) = io {
        val cleanOffsets = ReminderRules.encode(ReminderRules.decode(offsets))
        val cleanTime = ReminderRules.formatTime(ReminderRules.parseTime(reminderTime))
        db.holidayPrefDao().upsert(
            HolidayPrefEntity(
                holidayId = holidayId,
                notifyEnabled = enabled && cleanOffsets.isNotEmpty(),
                offsets = if (cleanOffsets.isEmpty()) ReminderRules.DEFAULT_OFFSETS else cleanOffsets,
                reminderTime = cleanTime
            )
        )
        refreshEverything()
    }

    fun resetHolidayPref(holidayId: String) = io {
        db.holidayPrefDao().deleteById(holidayId)
        refreshEverything()
    }

    fun setTheme(theme: String) = io {
        container.settings.setTheme(theme)
        WidgetUpdater.updateAll(app)
    }

    fun setDynamicColor(enabled: Boolean) = io {
        container.settings.setDynamicColor(enabled)
        WidgetUpdater.updateAll(app)
    }

    fun persistLanguage(tag: String) {
        // Use the app scope so the write is not cancelled when the activity recreates.
        app.launchBackground {
            container.settings.setLanguage(tag)
            refreshEverything()
        }
    }

    fun setDefaultReminders(offsets: String, time: String) = io {
        container.settings.setDefaultReminders(offsets, time)
        refreshEverything()
    }

    fun exportBackup(onResult: (String?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching {
                BackupCodec.encode(
                    BackupData(
                        events = db.eventDao().getAll(),
                        tasks = db.taskDao().getAll(),
                        notes = db.noteDao().getAll(),
                        holidayPrefs = db.holidayPrefDao().getAll(),
                        settings = container.settings.get()
                    )
                )
            }.getOrNull()
            withContext(Dispatchers.Main) { onResult(text) }
        }
    }

    fun importBackup(raw: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                val data = BackupCodec.decode(raw)
                db.withTransaction {
                    db.eventDao().deleteAll()
                    db.taskDao().deleteAll()
                    db.noteDao().deleteAll()
                    db.holidayPrefDao().deleteAll()
                    data.events.forEach { db.eventDao().insert(it) }
                    data.tasks.forEach { db.taskDao().insert(it) }
                    data.notes.forEach { db.noteDao().insert(it) }
                    data.holidayPrefs.forEach { db.holidayPrefDao().upsert(it) }
                }
                container.settings.replaceAll(data.settings)
                LocaleHelper.setLanguage(app, data.settings.language)
                refreshEverything()
            }.isSuccess
            withContext(Dispatchers.Main) { onResult(ok) }
        }
    }
}
