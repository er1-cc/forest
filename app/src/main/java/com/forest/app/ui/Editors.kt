@file:OptIn(ExperimentalMaterial3Api::class)

package com.forest.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.forest.app.R
import com.forest.app.data.EventEntity
import com.forest.app.data.TaskEntity
import com.forest.app.domain.EventColors
import com.forest.app.domain.ForestDates
import com.forest.app.domain.HolidayKind
import com.forest.app.domain.HolidayOccurrence
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.ReminderSpec
import com.forest.app.domain.RepeatRules
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

private fun editorDateLabel(date: LocalDate, today: LocalDate, locale: Locale): String =
    ForestDates.shortDate(date, locale, includeYear = date.year != today.year)

@Composable
private fun EditorHeader(title: String, onDismiss: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

@Composable
fun EventEditorSheet(
    initial: EventEntity?,
    defaultDate: LocalDate,
    defaultOffsets: String,
    defaultTime: String,
    onDismiss: () -> Unit,
    onSave: (EventEntity) -> Unit,
    onDelete: ((EventEntity) -> Unit)? = null
) {
    val today = rememberToday()
    val locale = currentLocale()
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var allDay by remember { mutableStateOf(initial?.allDay ?: true) }
    var startDate by remember { mutableStateOf(initial?.start() ?: defaultDate) }
    var startTime by remember { mutableStateOf(initial?.startLocalTime() ?: LocalTime.of(9, 0)) }
    var multiDay by remember { mutableStateOf(initial?.endDate != null) }
    var endDate by remember { mutableStateOf(initial?.end() ?: (initial?.start() ?: defaultDate)) }
    var endTimeEnabled by remember { mutableStateOf(initial?.endTime != null) }
    var endTime by remember { mutableStateOf(initial?.endLocalTime() ?: LocalTime.of(10, 0)) }
    var repeatRule by remember { mutableStateOf(RepeatRules.normalize(initial?.repeatRule)) }
    var color by remember { mutableStateOf(EventColors.normalize(initial?.color)) }
    var notifyEnabled by remember { mutableStateOf(initial?.notifyEnabled ?: true) }
    var offsets by remember { mutableStateOf(initial?.offsets ?: defaultOffsets) }
    var reminderTime by remember { mutableStateOf(initial?.reminderTime ?: defaultTime) }
    var titleError by remember { mutableStateOf(false) }
    var endDateError by remember { mutableStateOf(false) }
    var endTimeError by remember { mutableStateOf(false) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 2.dp, bottom = 24.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EditorHeader(
                title = stringResource(if (initial == null) R.string.event_new else R.string.event_edit),
                onDismiss = onDismiss
            )

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleError = false
                },
                label = { Text(stringResource(R.string.event_title_label)) },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text(stringResource(R.string.event_title_error)) }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.event_note_label)) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )

            SwitchRow(
                label = stringResource(R.string.event_all_day),
                checked = allDay,
                onCheckedChange = { allDay = it }
            )

            Text(
                text = stringResource(R.string.event_starts),
                style = MaterialTheme.typography.titleMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PickerField(
                    label = stringResource(R.string.event_start_date),
                    value = editorDateLabel(startDate, today, locale),
                    onClick = { showStartDatePicker = true },
                    modifier = Modifier.weight(1.3f)
                )
                if (!allDay) {
                    PickerField(
                        label = stringResource(R.string.event_start_time),
                        value = ReminderRules.formatTime(startTime),
                        onClick = { showStartTimePicker = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            SwitchRow(
                label = stringResource(R.string.event_ends_another_day),
                checked = multiDay,
                onCheckedChange = {
                    multiDay = it
                    endDateError = false
                    if (it && endDate.isBefore(startDate)) endDate = startDate
                }
            )
            if (multiDay) {
                PickerField(
                    label = stringResource(R.string.event_end_date),
                    value = editorDateLabel(endDate, today, locale),
                    onClick = { showEndDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (endDateError) ErrorText(stringResource(R.string.event_end_date_error))

            if (!allDay) {
                SwitchRow(
                    label = stringResource(R.string.event_end_time),
                    checked = endTimeEnabled,
                    onCheckedChange = {
                        endTimeEnabled = it
                        endTimeError = false
                    }
                )
                if (endTimeEnabled) {
                    PickerField(
                        label = stringResource(R.string.event_end_time_label),
                        value = ReminderRules.formatTime(endTime),
                        onClick = { showEndTimePicker = true },
                        modifier = Modifier.fillMaxWidth(0.55f)
                    )
                }
                if (endTimeError) ErrorText(stringResource(R.string.event_end_time_error))
            }

            Text(
                text = stringResource(R.string.event_repeat),
                style = MaterialTheme.typography.titleMedium
            )
            RepeatRuleChips(
                selected = repeatRule,
                onSelect = { repeatRule = it },
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = stringResource(R.string.event_color),
                style = MaterialTheme.typography.titleMedium
            )
            EventColorPicker(
                selected = color,
                onSelect = { color = it },
                modifier = Modifier.fillMaxWidth()
            )

            ReminderEditor(
                enabled = notifyEnabled,
                onEnabledChange = { notifyEnabled = it },
                offsets = offsets,
                onOffsetsChange = { offsets = it },
                reminderTime = reminderTime,
                onTimeChange = { reminderTime = it },
                allDay = allDay,
                atStartLabelRes = R.string.reminder_at_start,
                allowDisable = true,
                allowAtStart = !allDay
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (initial != null && onDelete != null) {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_delete))
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        titleError = cleanTitle.isEmpty()
                        endDateError = multiDay && endDate.isBefore(startDate) && !allDay
                        val sameDayTimedEnd = !allDay && endTimeEnabled &&
                            (!multiDay || endDate == startDate) && !endTime.isAfter(startTime)
                        endTimeError = sameDayTimedEnd
                        if (titleError || endDateError || endTimeError) return@Button

                        val decoded = ReminderRules.decode(offsets)
                        val cleanOffsets = ReminderRules.encode(decoded).ifEmpty { ReminderRules.DEFAULT_OFFSETS }
                        val now = System.currentTimeMillis()
                        val saved = EventEntity(
                            id = initial?.id ?: 0L,
                            title = cleanTitle,
                            note = note.trim(),
                            allDay = allDay,
                            startDate = startDate.toString(),
                            startTime = if (allDay) null else ReminderRules.formatTime(startTime),
                            endDate = if (multiDay) endDate.toString() else null,
                            endTime = if (!allDay && endTimeEnabled) ReminderRules.formatTime(endTime) else null,
                            repeatRule = RepeatRules.normalize(repeatRule),
                            notifyEnabled = notifyEnabled && decoded.isNotEmpty(),
                            offsets = cleanOffsets,
                            reminderTime = ReminderRules.formatTime(ReminderRules.parseTime(reminderTime)),
                            color = EventColors.normalize(color),
                            createdAt = initial?.createdAt ?: now,
                            updatedAt = now
                        )
                        onSave(saved)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showStartDatePicker) {
        ForestDatePickerDialog(
            initialDate = startDate,
            onDismiss = { showStartDatePicker = false },
            onPick = {
                startDate = it
                if (endDate.isBefore(it)) endDate = it
                endDateError = false
            }
        )
    }
    if (showEndDatePicker) {
        ForestDatePickerDialog(
            initialDate = endDate,
            onDismiss = { showEndDatePicker = false },
            onPick = {
                endDate = it
                endDateError = false
            }
        )
    }
    if (showStartTimePicker) {
        ForestTimePickerDialog(
            initial = startTime,
            title = stringResource(R.string.event_start_time),
            onDismiss = { showStartTimePicker = false },
            onPick = {
                startTime = it
                endTimeError = false
            }
        )
    }
    if (showEndTimePicker) {
        ForestTimePickerDialog(
            initial = endTime,
            title = stringResource(R.string.event_end_time_label),
            onDismiss = { showEndTimePicker = false },
            onPick = {
                endTime = it
                endTimeError = false
            }
        )
    }
    if (showDeleteConfirm && initial != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.event_delete_title)) },
            text = { Text(stringResource(R.string.event_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete?.invoke(initial)
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
fun TaskEditorSheet(
    initial: TaskEntity?,
    defaultDate: LocalDate,
    defaultOffsets: String,
    defaultTime: String,
    onDismiss: () -> Unit,
    onSave: (TaskEntity) -> Unit,
    onDelete: ((TaskEntity) -> Unit)? = null
) {
    val today = rememberToday()
    val locale = currentLocale()
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    var dueDate by remember { mutableStateOf(initial?.due() ?: defaultDate) }
    var hasTime by remember { mutableStateOf(initial?.dueTime != null) }
    var dueTime by remember { mutableStateOf(initial?.dueLocalTime() ?: LocalTime.of(9, 0)) }
    var repeatRule by remember { mutableStateOf(RepeatRules.normalize(initial?.repeatRule)) }
    var tag by remember { mutableStateOf(initial?.tag ?: "") }
    var notifyEnabled by remember { mutableStateOf(initial?.notifyEnabled ?: true) }
    var offsets by remember { mutableStateOf(initial?.offsets ?: defaultOffsets) }
    var reminderTime by remember { mutableStateOf(initial?.reminderTime ?: defaultTime) }
    var titleError by remember { mutableStateOf(false) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 2.dp, bottom = 24.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            EditorHeader(
                title = stringResource(if (initial == null) R.string.reminder_new else R.string.reminder_edit),
                onDismiss = onDismiss
            )

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    titleError = false
                },
                label = { Text(stringResource(R.string.reminder_title_label)) },
                isError = titleError,
                supportingText = if (titleError) {
                    { Text(stringResource(R.string.reminder_title_error)) }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.reminder_note_label)) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PickerField(
                    label = stringResource(R.string.reminder_due_date),
                    value = editorDateLabel(dueDate, today, locale),
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1.3f)
                )
                if (hasTime) {
                    PickerField(
                        label = stringResource(R.string.reminder_due_time),
                        value = ReminderRules.formatTime(dueTime),
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            SwitchRow(
                label = stringResource(R.string.reminder_has_time),
                checked = hasTime,
                onCheckedChange = { hasTime = it }
            )

            Text(
                text = stringResource(R.string.reminder_repeat),
                style = MaterialTheme.typography.titleMedium
            )
            RepeatRuleChips(
                selected = repeatRule,
                onSelect = { repeatRule = it },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = tag,
                onValueChange = { tag = it },
                label = { Text(stringResource(R.string.field_tag_label)) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )

            ReminderEditor(
                enabled = notifyEnabled,
                onEnabledChange = { notifyEnabled = it },
                offsets = offsets,
                onOffsetsChange = { offsets = it },
                reminderTime = reminderTime,
                onTimeChange = { reminderTime = it },
                allDay = !hasTime,
                atStartLabelRes = R.string.reminder_at_due_time,
                onDayLabelRes = R.string.reminder_on_due_date,
                allowDisable = true,
                allowAtStart = hasTime
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (initial != null && onDelete != null) {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_delete))
                    }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        titleError = cleanTitle.isEmpty()
                        if (titleError) return@Button
                        val decoded = ReminderRules.decode(offsets)
                        val cleanOffsets = ReminderRules.encode(decoded).ifEmpty { "h0" }
                        val now = System.currentTimeMillis()
                        val saved = TaskEntity(
                            id = initial?.id ?: 0L,
                            title = cleanTitle,
                            note = note.trim(),
                            dueDate = dueDate.toString(),
                            dueTime = if (hasTime) ReminderRules.formatTime(dueTime) else null,
                            done = initial?.done ?: false,
                            repeatRule = RepeatRules.normalize(repeatRule),
                            tag = tag.trim(),
                            notifyEnabled = notifyEnabled && decoded.isNotEmpty(),
                            offsets = cleanOffsets,
                            reminderTime = ReminderRules.formatTime(ReminderRules.parseTime(reminderTime)),
                            completedAt = initial?.completedAt,
                            createdAt = initial?.createdAt ?: now,
                            updatedAt = now
                        )
                        onSave(saved)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showDatePicker) {
        ForestDatePickerDialog(
            initialDate = dueDate,
            onDismiss = { showDatePicker = false },
            onPick = { dueDate = it }
        )
    }
    if (showTimePicker) {
        ForestTimePickerDialog(
            initial = dueTime,
            title = stringResource(R.string.reminder_due_time),
            onDismiss = { showTimePicker = false },
            onPick = { dueTime = it }
        )
    }
    if (showDeleteConfirm && initial != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.reminder_delete_title)) },
            text = { Text(stringResource(R.string.reminder_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete?.invoke(initial)
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
fun HolidayDetailSheet(
    occurrence: HolidayOccurrence,
    effectiveSpec: ReminderSpec,
    hasCustom: Boolean,
    onDismiss: () -> Unit,
    onSave: (enabled: Boolean, offsets: String, reminderTime: String) -> Unit,
    onReset: () -> Unit
) {
    val locale = currentLocale()
    var enabled by remember(occurrence.holiday.id) { mutableStateOf(effectiveSpec.enabled) }
    var offsets by remember(occurrence.holiday.id) { mutableStateOf(effectiveSpec.offsets) }
    var reminderTime by remember(occurrence.holiday.id) { mutableStateOf(effectiveSpec.reminderTime) }
    val isPublic = occurrence.holiday.kind == HolidayKind.PUBLIC

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 2.dp, bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isPublic) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Text(
                        text = stringResource(
                            if (isPublic) R.string.calendar_holiday_public_label
                            else R.string.calendar_holiday_commemoration_label
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isPublic) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                }
            }
            Text(
                text = stringResource(occurrence.holiday.nameRes),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = ForestDates.fullDate(occurrence.date, locale, includeYear = true, includeWeekday = true),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(
                    if (isPublic) R.string.holiday_source_public else R.string.holiday_source_commemoration
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(2.dp))
            ReminderEditor(
                enabled = enabled,
                onEnabledChange = { enabled = it },
                offsets = offsets,
                onOffsetsChange = { offsets = it },
                reminderTime = reminderTime,
                onTimeChange = { reminderTime = it },
                allDay = true,
                atStartLabelRes = R.string.reminder_on_day,
                onDayLabelRes = R.string.reminder_on_day,
                allowDisable = true,
                allowAtStart = false
            )
            Text(
                text = stringResource(R.string.holiday_repeats),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasCustom) {
                    TextButton(onClick = {
                        onReset()
                        onDismiss()
                    }) { Text(stringResource(R.string.holiday_reset_defaults)) }
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        onSave(enabled, offsets, reminderTime)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp)
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

@Composable
fun DefaultRemindersSheet(
    currentOffsets: String,
    currentTime: String,
    onDismiss: () -> Unit,
    onSave: (offsets: String, time: String) -> Unit
) {
    var offsets by remember { mutableStateOf(currentOffsets) }
    var reminderTime by remember { mutableStateOf(currentTime) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 2.dp, bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EditorHeader(
                title = stringResource(R.string.settings_reminders_sheet_title),
                onDismiss = onDismiss
            )
            Text(
                text = stringResource(R.string.settings_reminders_sheet_help),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            ReminderEditor(
                enabled = true,
                onEnabledChange = {},
                offsets = offsets,
                onOffsetsChange = { offsets = it },
                reminderTime = reminderTime,
                onTimeChange = { reminderTime = it },
                allDay = true,
                atStartLabelRes = R.string.reminder_on_day,
                onDayLabelRes = R.string.reminder_on_day,
                allowDisable = false,
                allowAtStart = false
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onSave(offsets, reminderTime)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp)
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}
