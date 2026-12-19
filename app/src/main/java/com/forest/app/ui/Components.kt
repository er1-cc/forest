package com.forest.app.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.forest.app.R
import com.forest.app.domain.EventColors
import com.forest.app.domain.LeadTime
import com.forest.app.domain.LeadUnit
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.RepeatRules
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale

@Composable
fun rememberToday(): LocalDate {
    val today by produceState(initialValue = LocalDate.now()) {
        while (true) {
            delay(30_000)
            value = LocalDate.now()
        }
    }
    return today
}

@Composable
fun currentLocale(): Locale {
    val configuration = LocalConfiguration.current
    return configuration.locales[0] ?: Locale.getDefault()
}

@Composable
fun leadLabel(
    rule: LeadTime,
    allDay: Boolean,
    @StringRes atStartLabelRes: Int,
    @StringRes onDayLabelRes: Int = R.string.reminder_on_day
): String = when {
    rule.unit == LeadUnit.DAYS -> pluralStringResource(R.plurals.days_before, rule.amount, rule.amount)
    rule.amount == 0 -> if (allDay) stringResource(onDayLabelRes) else stringResource(atStartLabelRes)
    else -> pluralStringResource(R.plurals.hours_before, rule.amount, rule.amount)
}

@Composable
fun leadSummary(
    offsets: String,
    allDay: Boolean,
    @StringRes atStartLabelRes: Int,
    @StringRes onDayLabelRes: Int = R.string.reminder_on_day
): String {
    val rules = ReminderRules.decode(offsets)
    val labels = mutableListOf<String>()
    for (rule in rules) {
        labels += leadLabel(rule, allDay, atStartLabelRes, onDayLabelRes)
    }
    return labels.joinToString(", ")
}

@StringRes
fun repeatLabelRes(rule: String): Int = when (RepeatRules.normalize(rule)) {
    RepeatRules.DAILY -> R.string.repeat_daily
    RepeatRules.WEEKDAYS -> R.string.repeat_weekdays
    RepeatRules.WEEKLY -> R.string.repeat_weekly
    RepeatRules.BIWEEKLY -> R.string.repeat_biweekly
    RepeatRules.MONTHLY -> R.string.repeat_monthly
    RepeatRules.QUARTERLY -> R.string.repeat_quarterly
    RepeatRules.YEARLY -> R.string.repeat_yearly
    else -> R.string.repeat_none
}

fun repeatLabel(context: Context, rule: String): String {
    val clean = RepeatRules.normalize(rule)
    return when {
        clean in RepeatRules.all -> context.getString(repeatLabelRes(clean))
        clean.startsWith(RepeatRules.PREFIX_DAYS) -> context.getString(
            R.string.repeat_every_n_days, RepeatRules.customValue(clean) ?: 1
        )
        clean.startsWith(RepeatRules.PREFIX_WEEKS) -> context.getString(
            R.string.repeat_every_n_weeks, RepeatRules.customValue(clean) ?: 1
        )
        clean.startsWith(RepeatRules.PREFIX_MONTHS) -> context.getString(
            R.string.repeat_every_n_months, RepeatRules.customValue(clean) ?: 1
        )
        clean.startsWith(RepeatRules.PREFIX_WEEKDAYS) -> {
            val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
            val names = RepeatRules.selectedWeekdays(clean).sorted().joinToString(", ") { day ->
                DayOfWeek.of(day).getDisplayName(TextStyle.SHORT, locale)
            }
            context.getString(R.string.repeat_on_weekdays, names)
        }
        else -> context.getString(R.string.repeat_custom)
    }
}

@Composable
fun repeatLabel(rule: String): String = repeatLabel(LocalContext.current, rule)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RepeatRuleChips(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clean = RepeatRules.normalize(selected)
    var showCustom by remember { mutableStateOf(false) }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        RepeatRules.all.forEach { rule ->
            FilterChip(
                selected = clean == rule,
                onClick = { onSelect(rule) },
                label = { Text(stringResource(repeatLabelRes(rule))) },
                leadingIcon = if (clean == rule) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else null
            )
        }
        FilterChip(
            selected = RepeatRules.isCustom(clean),
            onClick = { showCustom = true },
            label = { Text(stringResource(R.string.repeat_custom)) },
            leadingIcon = if (RepeatRules.isCustom(clean)) {
                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
            } else null
        )
    }

    if (showCustom) {
        CustomRepeatDialog(
            initial = clean,
            onDismiss = { showCustom = false },
            onPick = { rule ->
                onSelect(rule)
                showCustom = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomRepeatDialog(
    initial: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    val context = LocalContext.current
    val locale = currentLocale()
    var mode by remember {
        mutableStateOf(
            when {
                initial.startsWith(RepeatRules.PREFIX_WEEKDAYS) -> 3
                initial.startsWith(RepeatRules.PREFIX_WEEKS) -> 1
                initial.startsWith(RepeatRules.PREFIX_MONTHS) -> 2
                else -> 0
            }
        )
    }
    var amount by remember { mutableStateOf((RepeatRules.customValue(initial) ?: 2).toString()) }
    var days by remember {
        mutableStateOf(
            RepeatRules.selectedWeekdays(initial).ifEmpty { setOf(LocalDate.now().dayOfWeek.value) }
        )
    }
    val number = amount.toIntOrNull()
    val limit = when (mode) { 0 -> 365; 1 -> 52; 2 -> 24; else -> 1 }
    val valid = if (mode == 3) days.isNotEmpty() else number != null && number in 1..limit
    val candidate = when {
        mode == 0 -> RepeatRules.everyDays(number ?: 1)
        mode == 1 -> RepeatRules.everyWeeks(number ?: 1)
        mode == 2 -> RepeatRules.everyMonths(number ?: 1)
        else -> RepeatRules.onWeekdays(days)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.repeat_custom_title)) },
        text = {
            Column {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val modes = listOf(
                        R.string.repeat_unit_days,
                        R.string.repeat_unit_weeks,
                        R.string.repeat_unit_months,
                        R.string.repeat_unit_weekdays
                    )
                    modes.forEachIndexed { index, labelRes ->
                        FilterChip(
                            selected = mode == index,
                            onClick = { mode = index },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (mode == 3) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..7).forEach { day ->
                            val selectedDay = day in days
                            FilterChip(
                                selected = selectedDay,
                                onClick = {
                                    days = if (selectedDay) days - day else days + day
                                },
                                label = {
                                    Text(
                                        DayOfWeek.of(day)
                                            .getDisplayName(TextStyle.NARROW, locale)
                                            .uppercase(locale)
                                    )
                                }
                            )
                        }
                    }
                    if (days.isEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.repeat_pick_days),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { input ->
                            if (input.length <= 3 && input.all { it.isDigit() }) amount = input
                        },
                        label = { Text(stringResource(R.string.repeat_every_amount)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (valid && candidate != RepeatRules.NONE) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = repeatLabel(context, candidate),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid && candidate != RepeatRules.NONE,
                onClick = { onPick(candidate) }
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@StringRes
private fun colorLabelRes(key: String): Int = when (EventColors.normalize(key)) {
    EventColors.RED -> R.string.color_red
    EventColors.ORANGE -> R.string.color_orange
    EventColors.YELLOW -> R.string.color_yellow
    EventColors.GREEN -> R.string.color_green
    EventColors.BLUE -> R.string.color_blue
    EventColors.PURPLE -> R.string.color_purple
    EventColors.PINK -> R.string.color_pink
    else -> R.string.color_default
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventColorPicker(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clean = EventColors.normalize(selected)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EventColors.all.forEach { key ->
            val swatch = EventColors.argb(key)?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
            val isSelected = clean == key
            val description = stringResource(colorLabelRes(key))
            Surface(
                onClick = { onSelect(key) },
                shape = CircleShape,
                color = swatch,
                border = BorderStroke(
                    if (isSelected) 2.5.dp else 1.dp,
                    if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .size(34.dp)
                    .semantics {
                        contentDescription = description
                        this.selected = isSelected
                    }
            ) {
                if (isSelected) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = if (swatch.luminance() > 0.55f) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TagBadge(text: String, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
fun EmptyStateCard(
    iconRes: Int,
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun PickerField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForestDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val picked = state.selectedDateMillis?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    } ?: initialDate
                    onPick(picked)
                    onDismiss()
                }
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    ) {
        DatePicker(state = state, showModeToggle = false)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForestTimePickerDialog(
    initial: LocalTime,
    title: String,
    onDismiss: () -> Unit,
    onPick: (LocalTime) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = true
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onPick(LocalTime.of(state.hour, state.minute))
                    onDismiss()
                }
            ) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun AddLeadDialog(
    allDay: Boolean,
    @StringRes atStartLabelRes: Int,
    allowAtStart: Boolean,
    onDismiss: () -> Unit,
    onAdd: (LeadTime) -> Unit
) {
    var unit by remember { mutableStateOf(LeadUnit.DAYS) }
    var amountText by remember { mutableStateOf("2") }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reminder_add_title)) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = unit == LeadUnit.DAYS,
                        onClick = {
                            unit = LeadUnit.DAYS
                            showError = false
                        },
                        label = { Text(stringResource(R.string.reminder_unit_days)) },
                        leadingIcon = if (unit == LeadUnit.DAYS) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null
                    )
                    FilterChip(
                        selected = unit == LeadUnit.HOURS,
                        onClick = {
                            unit = LeadUnit.HOURS
                            showError = false
                        },
                        label = { Text(stringResource(R.string.reminder_unit_hours)) },
                        leadingIcon = if (unit == LeadUnit.HOURS) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        if (input.length <= 3 && input.all { it.isDigit() }) {
                            amountText = input
                            showError = false
                        }
                    },
                    label = {
                        Text(
                            stringResource(
                                if (unit == LeadUnit.DAYS) R.string.reminder_amount_days else R.string.reminder_amount_hours
                            )
                        )
                    },
                    singleLine = true,
                    isError = showError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = if (showError) {
                        {
                            Text(
                                stringResource(
                                    if (unit == LeadUnit.DAYS) R.string.reminder_amount_error_days else R.string.reminder_amount_error_hours
                                )
                            )
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                if (allowAtStart && !allDay) {
                    Spacer(Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = {
                            onAdd(LeadTime(LeadUnit.HOURS, 0))
                            onDismiss()
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(atStartLabelRes))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val max = if (unit == LeadUnit.DAYS) 365 else 168
                    val amount = amountText.toIntOrNull()
                    if (amount == null || amount < 1 || amount > max) {
                        showError = true
                    } else {
                        onAdd(LeadTime(unit, amount))
                        onDismiss()
                    }
                }
            ) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun ReminderEditor(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    offsets: String,
    onOffsetsChange: (String) -> Unit,
    reminderTime: String,
    onTimeChange: (String) -> Unit,
    allDay: Boolean,
    @StringRes atStartLabelRes: Int = R.string.reminder_at_start,
    @StringRes onDayLabelRes: Int = R.string.reminder_on_day,
    allowDisable: Boolean = true,
    allowAtStart: Boolean = false,
    modifier: Modifier = Modifier,
    containerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    val active = if (allowDisable) enabled else true
    val rules = ReminderRules.decode(offsets)
    var showAddDialog by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(240)),
        shape = RoundedCornerShape(24.dp),
        color = containerColor
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (allowDisable) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.reminder_notify_me),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (enabled) {
                                leadSummary(offsets, allDay, atStartLabelRes, onDayLabelRes)
                                    .ifEmpty { stringResource(R.string.reminder_off_item) }
                            } else {
                                stringResource(R.string.reminder_off_item)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = enabled, onCheckedChange = onEnabledChange)
                }
            }

            if (active) {
                if (allowDisable) Spacer(Modifier.height(4.dp))
                rules.forEach { rule ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = leadLabel(rule, allDay, atStartLabelRes, onDayLabelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        if (allowDisable || rules.size > 1) {
                            IconButton(
                                onClick = {
                                    val next = rules.filterNot { it == rule }
                                    onOffsetsChange(ReminderRules.encode(next))
                                    if (next.isEmpty() && allowDisable) onEnabledChange(false)
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.reminder_remove_timing),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.reminder_add_timing))
                }

                val needsTime = allDay || rules.any { it.unit == LeadUnit.DAYS }
                if (needsTime) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.reminder_notification_time),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.reminder_time_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = { showTimePicker = true },
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(ReminderRules.formatTime(ReminderRules.parseTime(reminderTime)))
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(2.dp))
            }
        }
    }

    if (showAddDialog) {
        AddLeadDialog(
            allDay = allDay,
            atStartLabelRes = atStartLabelRes,
            allowAtStart = allowAtStart,
            onDismiss = { showAddDialog = false },
            onAdd = { lead ->
                onOffsetsChange(ReminderRules.encode(rules + lead))
            }
        )
    }

    if (showTimePicker) {
        ForestTimePickerDialog(
            initial = ReminderRules.parseTime(reminderTime),
            title = stringResource(R.string.reminder_time_picker_title),
            onDismiss = { showTimePicker = false },
            onPick = { onTimeChange(ReminderRules.formatTime(it)) }
        )
    }
}
