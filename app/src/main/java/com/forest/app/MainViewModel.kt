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
import com.forest.app.data.PcSync
import com.forest.app.data.TaskEntity
import com.forest.app.domain.IcsCodec
import com.forest.app.domain.PcSyncProtocol
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.RepeatRules
import com.forest.app.reminders.ReminderScheduler
import com.forest.app.update.UpdateInfo
import com.forest.app.update.UpdateManager
import com.forest.app.update.UpdateUiState
import com.forest.app.update.UpdateVerificationException
import com.forest.app.widgets.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

data class UndoAction(
    val id: Long,
    val messageRes: Int,
    val restore: suspend () -> Unit
)

sealed interface PcSyncState {
    object Idle : PcSyncState
    object Syncing : PcSyncState
    data class Done(val syncedAt: Long, val events: Int, val tasks: Int, val notes: Int) : PcSyncState
    data class Error(val reason: String) : PcSyncState
}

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

    val updateState: MutableStateFlow<UpdateUiState> = MutableStateFlow(UpdateUiState.Idle)
    val undo: MutableStateFlow<UndoAction?> = MutableStateFlow(null)
    val pcSyncState: MutableStateFlow<PcSyncState> = MutableStateFlow(PcSyncState.Idle)
    private val pcSyncMutex = Mutex()

    init {
        // Auto sync: push to the PC app shortly after the app opens and after every data change.
        viewModelScope.launch {
            combine(events, tasks, notes, holidayPrefs, settings) { _, _, _, _, _ -> Unit }
                .collectLatest {
                    delay(2500)
                    autoSyncToPc()
                }
        }
    }

    private suspend fun offerUndo(messageRes: Int, restore: suspend () -> Unit) {
        withContext(Dispatchers.Main) {
            undo.value = UndoAction(System.nanoTime(), messageRes, restore)
        }
    }

    fun performUndo(id: Long) {
        val item = undo.value
        if (item == null || item.id != id) return
        undo.value = null
        io {
            item.restore()
            refreshEverything()
        }
    }

    fun dismissUndo(id: Long) {
        if (undo.value?.id == id) undo.value = null
    }
    private var autoUpdateChecked = false
    private var updateFile: File? = null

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
        offerUndo(R.string.undo_event_deleted) { db.eventDao().insert(event) }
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
        offerUndo(R.string.undo_task_deleted) { db.taskDao().insert(task) }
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

    fun deleteNote(id: Long, undoable: Boolean = true) = io {
        val existing = if (undoable) db.noteDao().getById(id) else null
        db.noteDao().deleteById(id)
        if (existing != null) {
            offerUndo(R.string.undo_note_deleted) { db.noteDao().insert(existing) }
        }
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

    fun setAccent(accent: String) = io {
        container.settings.setAccent(accent)
        WidgetUpdater.updateAll(app)
    }

    fun setFont(font: String) = io {
        container.settings.setFont(font)
    }

    fun setWeekStart(weekStart: String) = io {
        container.settings.setWeekStart(weekStart)
        WidgetUpdater.updateAll(app)
    }

    fun checkForUpdate(silent: Boolean) {
        if (silent) {
            if (autoUpdateChecked) return
            autoUpdateChecked = true
            if (!UpdateManager.shouldAutoCheck(app)) return
        } else {
            autoUpdateChecked = true
            updateState.value = UpdateUiState.Checking
        }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { UpdateManager.checkForUpdate() }
            }
            UpdateManager.markChecked(app)
            result.onSuccess { info ->
                if (info != null) {
                    if (silent && info.versionName == UpdateManager.skippedVersion(app)) return@onSuccess
                    updateState.value = UpdateUiState.Available(info)
                } else if (!silent) {
                    updateState.value = UpdateUiState.UpToDate
                }
            }.onFailure {
                if (!silent) updateState.value = UpdateUiState.Error(R.string.update_error_check)
            }
        }
    }

    fun skipUpdate(version: String) {
        UpdateManager.skipVersion(app, version)
        updateState.value = UpdateUiState.Idle
    }

    fun downloadUpdate(info: UpdateInfo) {
        updateState.value = UpdateUiState.Downloading(0)
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    UpdateManager.downloadAndVerify(app, info) { progress ->
                        updateState.value = UpdateUiState.Downloading(progress)
                    }
                }
            }
            result.onSuccess { file ->
                updateFile = file
                updateState.value = UpdateUiState.ReadyToInstall(info)
            }.onFailure { error ->
                updateState.value = UpdateUiState.Error(
                    if (error is UpdateVerificationException) R.string.update_error_verify
                    else R.string.update_error_download
                )
            }
        }
    }

    fun installUpdate() {
        val file = updateFile
        if (file == null) {
            updateState.value = UpdateUiState.Idle
            return
        }
        when (UpdateManager.startInstall(app, file)) {
            UpdateManager.InstallResult.STARTED -> updateState.value = UpdateUiState.Idle
            // Keep the dialog open so the user can tap Install again after allowing installs.
            UpdateManager.InstallResult.NEED_PERMISSION -> Unit
            UpdateManager.InstallResult.FAILED -> updateState.value = UpdateUiState.Error(R.string.update_error_install)
        }
    }

    fun dismissUpdate() {
        val state = updateState.value
        if (state is UpdateUiState.Downloading || state is UpdateUiState.Checking) return
        updateState.value = UpdateUiState.Idle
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

    private suspend fun buildBackupJson(): String = BackupCodec.encode(
        BackupData(
            events = db.eventDao().getAll(),
            tasks = db.taskDao().getAll(),
            notes = db.noteDao().getAll(),
            holidayPrefs = db.holidayPrefDao().getAll(),
            settings = container.settings.get()
        )
    )

    fun exportBackup(onResult: (String?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching { buildBackupJson() }.getOrNull()
            withContext(Dispatchers.Main) { onResult(text) }
        }
    }

    private suspend fun pushToPc(address: String, code: String): PcSyncState {
        val payload = runCatching { buildBackupJson() }.getOrNull()
            ?: return PcSyncState.Error("server")
        val result = PcSync.push(app, address, code, payload)
        return if (result.ok) {
            PcSyncState.Done(result.syncedAt, result.events, result.tasks, result.notes)
        } else {
            PcSyncState.Error(result.error ?: "server")
        }
    }

    private suspend fun autoSyncToPc() {
        val config = PcSync.config(app)
        if (!config.autoSync || config.address.isEmpty() || config.code.length != 6) return
        val state = withContext(Dispatchers.IO) {
            pcSyncMutex.withLock { pushToPc(config.address, config.code) }
        }
        withContext(Dispatchers.Main) { pcSyncState.value = state }
    }

    fun syncToPc(addressRaw: String, codeRaw: String, onDone: (PcSyncState) -> Unit) {
        val address = PcSyncProtocol.normalizeAddress(addressRaw)
        val code = PcSyncProtocol.cleanCode(codeRaw)
        if (address.isEmpty()) {
            val state = PcSyncState.Error("address")
            pcSyncState.value = state
            onDone(state)
            return
        }
        if (code.length != 6) {
            val state = PcSyncState.Error("code")
            pcSyncState.value = state
            onDone(state)
            return
        }
        PcSync.saveConfig(app, address, code)
        pcSyncState.value = PcSyncState.Syncing
        viewModelScope.launch {
            val state = withContext(Dispatchers.IO) {
                pcSyncMutex.withLock { pushToPc(address, code) }
            }
            pcSyncState.value = state
            onDone(state)
        }
    }

    fun setPcAutoSync(enabled: Boolean) {
        PcSync.setAutoSync(app, enabled)
        if (enabled) {
            viewModelScope.launch { autoSyncToPc() }
        }
    }

    fun exportIcs(onResult: (String?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching { IcsCodec.encode(db.eventDao().getAll()) }.getOrNull()
            withContext(Dispatchers.Main) { onResult(text) }
        }
    }

    fun importIcs(raw: String, onResult: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = runCatching {
                val parsed = IcsCodec.decode(raw)
                parsed.forEach { db.eventDao().insert(it) }
                refreshEverything()
                parsed.size
            }.getOrDefault(-1)
            withContext(Dispatchers.Main) { onResult(count) }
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
