package com.forest.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forest.app.MainViewModel
import com.forest.app.R
import com.forest.app.data.AppSettings
import com.forest.app.data.EventEntity
import com.forest.app.data.HolidayPrefEntity
import com.forest.app.data.TaskEntity
import com.forest.app.domain.ForestDates
import com.forest.app.domain.HolidayKind
import com.forest.app.domain.HolidayOccurrence
import com.forest.app.domain.Holidays
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.ReminderSpec
import com.forest.app.domain.RepeatRules
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private data class DayEvent(val event: EventEntity, val occurrenceStart: LocalDate)

private data class AgendaDay(
    val date: LocalDate,
    val holidays: MutableList<HolidayOccurrence> = mutableListOf(),
    val events: MutableList<DayEvent> = mutableListOf(),
    val tasks: MutableList<TaskEntity> = mutableListOf()
)

@Composable
fun CalendarScreen(
    viewModel: MainViewModel,
    events: List<EventEntity>,
    tasks: List<TaskEntity>,
    holidayPrefs: Map<String, HolidayPrefEntity>,
    settings: AppSettings,
    request: CalendarRequest?,
    onRequestConsumed: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = rememberToday()
    val locale = currentLocale()
    val currentMonth = YearMonth.from(today)

    var displayedMonthText by rememberSaveable { mutableStateOf(currentMonth.toString()) }
    val displayedMonth = runCatching { YearMonth.parse(displayedMonthText) }.getOrDefault(currentMonth)
    var selectedDateText by rememberSaveable { mutableStateOf(today.toString()) }
    val selectedDate = runCatching { LocalDate.parse(selectedDateText) }.getOrDefault(today)
    var viewMode by rememberSaveable { mutableStateOf("month") }
    val agendaMode = viewMode == "agenda"

    var showEventEditor by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<EventEntity?>(null) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var newEventDate by remember { mutableStateOf(today) }
    var detailHolidayId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailHolidayDate by rememberSaveable { mutableStateOf<String?>(null) }

    fun openNewEvent() {
        editingEvent = null
        newEventDate = if (agendaMode) today else selectedDate
        showEventEditor = true
    }

    fun moveMonth(month: YearMonth) {
        displayedMonthText = month.toString()
        if (YearMonth.from(selectedDate) != month) {
            selectedDateText = (if (month == YearMonth.from(today)) today else month.atDay(1)).toString()
        }
    }

    LaunchedEffect(request?.id) {
        val req = request ?: return@LaunchedEffect
        // A new deep link replaces whatever sheet was open from an earlier visit.
        showEventEditor = false
        editingEvent = null
        editingTask = null
        detailHolidayId = null
        detailHolidayDate = null
        val date = req.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (date != null) {
            displayedMonthText = YearMonth.from(date).toString()
            selectedDateText = date.toString()
        }
        if (req.agenda) {
            viewMode = "agenda"
        }
        if (req.openNew) {
            viewMode = "month"
            editingEvent = null
            newEventDate = date ?: selectedDate
            showEventEditor = true
        }
        if (req.eventId != null) {
            val event = events.firstOrNull { it.id == req.eventId }
            if (event != null) {
                editingEvent = event
                newEventDate = event.start()
                displayedMonthText = YearMonth.from(event.start()).toString()
                selectedDateText = event.start().toString()
                showEventEditor = true
            }
        }
        if (req.holidayId != null && req.holidayDate != null) {
            detailHolidayId = req.holidayId
            detailHolidayDate = req.holidayDate
        }
        onRequestConsumed()
    }

    val firstOfMonth = displayedMonth.atDay(1)
    val gridStart = firstOfMonth.minusDays((firstOfMonth.dayOfWeek.value - 1).toLong())
    val gridDays = remember(displayedMonthText) { (0..41).map { gridStart.plusDays(it.toLong()) } }
    val gridEnd = gridStart.plusDays(41)
    val holidaysByDate = remember(displayedMonthText) {
        Holidays.occurrences(gridStart, gridEnd).groupBy { it.date }.mapValues { it.value.first() }
    }
    val eventDateSet = remember(events, gridDays.first().toString(), gridDays.last().toString()) {
        val set = mutableSetOf<LocalDate>()
        events.forEach { event ->
            val rule = RepeatRules.normalize(event.repeatRule)
            val duration = ChronoUnit.DAYS.between(event.start(), event.end()).coerceAtLeast(0)
            val starts = RepeatRules.occurrenceStarts(
                start = event.start(),
                rule = rule,
                from = gridStart.minusDays(duration),
                to = gridEnd,
                limit = 500
            )
            starts.forEach { occurrenceStart ->
                var day = if (occurrenceStart.isBefore(gridStart)) gridStart else occurrenceStart
                val occurrenceEnd = occurrenceStart.plusDays(duration)
                val end = if (occurrenceEnd.isAfter(gridEnd)) gridEnd else occurrenceEnd
                while (!day.isAfter(end)) {
                    set += day
                    day = day.plusDays(1)
                }
            }
        }
        set
    }
    val taskDateSet = remember(tasks, displayedMonthText) {
        tasks.filter { !it.done && YearMonth.from(it.due()) == displayedMonth }.map { it.due() }.toSet()
    }

    val dayHolidays = Holidays.onDate(selectedDate)
    val dayEvents = events.mapNotNull { event ->
        val rule = RepeatRules.normalize(event.repeatRule)
        RepeatRules.occurrenceStartForDay(event.start(), rule, event.end(), selectedDate)
            ?.let { DayEvent(event, it) }
    }.sortedWith(
        compareBy(
            { eventTime(it.event, selectedDate, it.occurrenceStart)?.toString() ?: "" },
            { it.event.title.lowercase(locale) }
        )
    )
    val dayTasks = tasks.filter { it.due() == selectedDate }
        .sortedWith(compareBy({ it.done }, { it.dueTime ?: "" }, { it.title.lowercase(locale) }))

    val agendaDays = remember(events, tasks, today) {
        val horizon = today.plusDays(27)
        val map = sortedMapOf<LocalDate, AgendaDay>()
        Holidays.occurrences(today, horizon).forEach { occurrence ->
            map.getOrPut(occurrence.date) { AgendaDay(occurrence.date) }.holidays += occurrence
        }
        events.forEach { event ->
            val rule = RepeatRules.normalize(event.repeatRule)
            val duration = ChronoUnit.DAYS.between(event.start(), event.end()).coerceAtLeast(0)
            val starts = RepeatRules.occurrenceStarts(
                start = event.start(),
                rule = rule,
                from = today.minusDays(duration),
                to = horizon,
                limit = 400
            )
            starts.forEach { occurrenceStart ->
                var day = if (occurrenceStart.isBefore(today)) today else occurrenceStart
                val occurrenceEnd = occurrenceStart.plusDays(duration)
                val end = if (occurrenceEnd.isAfter(horizon)) horizon else occurrenceEnd
                while (!day.isAfter(end)) {
                    map.getOrPut(day) { AgendaDay(day) }.events += DayEvent(event, occurrenceStart)
                    day = day.plusDays(1)
                }
            }
        }
        tasks.filter { !it.done && !it.due().isBefore(today) && !it.due().isAfter(horizon) }
            .forEach { task ->
                map.getOrPut(task.due()) { AgendaDay(task.due()) }.tasks += task
            }
        map.values.toList()
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (agendaMode) stringResource(R.string.calendar_view_agenda)
                            else ForestDates.monthYear(displayedMonth, locale),
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onOpenSearch) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.search_open_desc)
                            )
                        }
                        if (!agendaMode && (displayedMonth != currentMonth || selectedDate != today)) {
                            IconButton(onClick = {
                                displayedMonthText = currentMonth.toString()
                                selectedDateText = today.toString()
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_calendar),
                                    contentDescription = stringResource(R.string.calendar_today_desc)
                                )
                            }
                        }
                        if (!agendaMode) {
                            IconButton(onClick = { moveMonth(displayedMonth.minusMonths(1)) }) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.calendar_prev_month)
                                )
                            }
                            IconButton(onClick = { moveMonth(displayedMonth.plusMonths(1)) }) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.calendar_next_month)
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !agendaMode,
                            onClick = { viewMode = "month" },
                            label = { Text(stringResource(R.string.calendar_view_month)) },
                            leadingIcon = if (!agendaMode) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null
                        )
                        FilterChip(
                            selected = agendaMode,
                            onClick = { viewMode = "agenda" },
                            label = { Text(stringResource(R.string.calendar_view_agenda)) },
                            leadingIcon = if (agendaMode) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null
                        )
                    }
                }
            }

            if (agendaMode) {
                if (agendaDays.isEmpty()) {
                    item {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_calendar,
                            title = stringResource(R.string.calendar_agenda_empty_title),
                            body = stringResource(R.string.calendar_agenda_empty_body)
                        )
                    }
                } else {
                    agendaDays.forEach { day ->
                        item(key = "agenda-header-${day.date}") {
                            val relative = when (day.date) {
                                today -> stringResource(R.string.action_today)
                                today.plusDays(1) -> stringResource(R.string.widget_tomorrow)
                                else -> null
                            }
                            val dateLabel = ForestDates.fullDate(
                                date = day.date,
                                locale = locale,
                                includeYear = day.date.year != today.year,
                                includeWeekday = true
                            )
                            Text(
                                text = if (relative != null) "$relative · $dateLabel" else dateLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                            )
                        }
                        items(day.holidays, key = { "agenda-holiday-${day.date}-${it.holiday.id}" }) { occurrence ->
                            val pref = holidayPrefs[occurrence.holiday.id]
                            val spec = pref?.reminderSpec() ?: ReminderSpec(true, settings.defaultOffsets, settings.defaultTime)
                            HolidayCard(
                                occurrence = occurrence,
                                notificationsEnabled = spec.enabled,
                                onClick = {
                                    detailHolidayId = occurrence.holiday.id
                                    detailHolidayDate = occurrence.date.toString()
                                }
                            )
                        }
                        items(
                            day.events.sortedWith(
                                compareBy(
                                    { eventTime(it.event, day.date, it.occurrenceStart)?.toString() ?: "" },
                                    { it.event.title.lowercase(locale) }
                                )
                            ),
                            key = { "agenda-event-${day.date}-${it.event.id}" }
                        ) { item ->
                            EventCard(
                                event = item.event,
                                day = day.date,
                                occurrenceStart = item.occurrenceStart,
                                today = today,
                                locale = locale,
                                onClick = {
                                    editingEvent = item.event
                                    showEventEditor = true
                                }
                            )
                        }
                        items(
                            day.tasks.sortedWith(
                                compareBy({ it.dueTime ?: "" }, { it.title.lowercase(locale) })
                            ),
                            key = { "agenda-task-${day.date}-${it.id}" }
                        ) { task ->
                            TaskCard(
                                task = task,
                                locale = locale,
                                onToggle = { done -> viewModel.setTaskDone(task, done) },
                                onClick = { editingTask = task }
                            )
                        }
                    }
                }
            } else {
                item {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (offset in 0..6) {
                            val weekday = DayOfWeek.of(offset + 1)
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                Text(
                                    text = ForestDates.weekdayNarrow(weekday, locale).uppercase(locale),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (row in 0..5) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                for (column in 0..6) {
                                    val date = gridDays[row * 7 + column]
                                    DayCell(
                                        date = date,
                                        inMonth = YearMonth.from(date) == displayedMonth,
                                        isToday = date == today,
                                        isSelected = date == selectedDate,
                                        holiday = holidaysByDate[date],
                                        hasEvent = date in eventDateSet,
                                        hasTask = date in taskDateSet,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            selectedDateText = date.toString()
                                            if (YearMonth.from(date) != displayedMonth) {
                                                displayedMonthText = YearMonth.from(date).toString()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SelectedDayCard(date = selectedDate, today = today, locale = locale)
                }

                if (dayHolidays.isEmpty() && dayEvents.isEmpty() && dayTasks.isEmpty()) {
                    item {
                        EmptyStateCard(
                            iconRes = R.drawable.ic_tree,
                            title = stringResource(R.string.calendar_no_plans_title),
                            body = stringResource(R.string.calendar_no_plans_body)
                        )
                    }
                } else {
                    items(dayHolidays, key = { "holiday-${it.holiday.id}" }) { occurrence ->
                        val pref = holidayPrefs[occurrence.holiday.id]
                        val spec = pref?.reminderSpec() ?: ReminderSpec(true, settings.defaultOffsets, settings.defaultTime)
                        HolidayCard(
                            occurrence = occurrence,
                            notificationsEnabled = spec.enabled,
                            onClick = {
                                detailHolidayId = occurrence.holiday.id
                                detailHolidayDate = occurrence.date.toString()
                            }
                        )
                    }
                    items(dayEvents, key = { "event-${it.event.id}" }) { item ->
                        EventCard(
                            event = item.event,
                            day = selectedDate,
                            occurrenceStart = item.occurrenceStart,
                            today = today,
                            locale = locale,
                            onClick = {
                                editingEvent = item.event
                                showEventEditor = true
                            }
                        )
                    }
                    items(dayTasks, key = { "task-${it.id}" }) { task ->
                        TaskCard(
                            task = task,
                            locale = locale,
                            onToggle = { done -> viewModel.setTaskDone(task, done) },
                            onClick = { editingTask = task }
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { openNewEvent() },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.calendar_add_event)) },
            shape = RoundedCornerShape(50),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        )
    }

    if (showEventEditor) {
        val eventBeingEdited = editingEvent
        EventEditorSheet(
            initial = eventBeingEdited,
            defaultDate = if (eventBeingEdited == null) newEventDate else eventBeingEdited.start(),
            defaultOffsets = settings.defaultOffsets,
            defaultTime = settings.defaultTime,
            onDismiss = {
                showEventEditor = false
                editingEvent = null
            },
            onSave = { event ->
                viewModel.saveEvent(event)
                editingEvent = null
            },
            onDelete = { event -> viewModel.deleteEvent(event) }
        )
    }

    val holidayIdOpen = detailHolidayId
    val holidayDateOpen = detailHolidayDate
    if (holidayIdOpen != null && holidayDateOpen != null) {
        val holidayDate = runCatching { LocalDate.parse(holidayDateOpen) }.getOrNull()
        val defin = Holidays.byId(holidayIdOpen)
        if (holidayDate != null && defin != null && Holidays.dateFor(defin, holidayDate.year) == holidayDate) {
            val occurrence = HolidayOccurrence(defin, holidayDate)
            val pref = holidayPrefs[holidayIdOpen]
            val spec = pref?.reminderSpec() ?: ReminderSpec(true, settings.defaultOffsets, settings.defaultTime)
            HolidayDetailSheet(
                occurrence = occurrence,
                effectiveSpec = spec,
                hasCustom = pref != null,
                onDismiss = {
                    detailHolidayId = null
                    detailHolidayDate = null
                },
                onSave = { enabled, offsets, time ->
                    viewModel.saveHolidayPref(holidayIdOpen, enabled, offsets, time)
                },
                onReset = { viewModel.resetHolidayPref(holidayIdOpen) }
            )
        }
    }

    val taskEditing = editingTask
    if (taskEditing != null) {
        TaskEditorSheet(
            initial = taskEditing,
            defaultDate = selectedDate,
            defaultOffsets = "h0",
            defaultTime = settings.defaultTime,
            onDismiss = { editingTask = null },
            onSave = { task ->
                viewModel.saveTask(task)
                editingTask = null
            },
            onDelete = { task ->
                viewModel.deleteTask(task)
                editingTask = null
            }
        )
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    holiday: HolidayOccurrence?,
    hasEvent: Boolean,
    hasTask: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val locale = currentLocale()
    val holidayName = holiday?.let { stringResource(it.holiday.nameRes) }
    val description = buildString {
        append(ForestDates.weekdayDate(date, locale))
        if (holidayName != null) append(" · ").append(holidayName)
    }
    val textColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isToday -> MaterialTheme.colorScheme.primary
        inMonth -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    }
    Column(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics {
                selected = isSelected
                contentDescription = description
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                .then(
                    if (isToday && !isSelected) {
                        Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )
        }
        Row(
            modifier = Modifier.height(8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (holiday != null) MarkerDot(MaterialTheme.colorScheme.tertiary)
            if (hasEvent) MarkerDot(MaterialTheme.colorScheme.primary)
            if (hasTask) MarkerDot(MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun MarkerDot(color: Color) {
    Box(
        modifier = Modifier
            .size(4.dp)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
private fun SelectedDayCard(date: LocalDate, today: LocalDate, locale: Locale) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ForestDates.capitalize(
                        date.dayOfWeek.getDisplayName(TextStyle.FULL, locale),
                        locale
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = ForestDates.fullDate(
                        date = date,
                        locale = locale,
                        includeYear = date.year != today.year,
                        includeWeekday = false
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                )
            }
            if (date == today) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = stringResource(R.string.action_today),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HolidayCard(
    occurrence: HolidayOccurrence,
    notificationsEnabled: Boolean,
    onClick: () -> Unit
) {
    val isPublic = occurrence.holiday.kind == HolidayKind.PUBLIC
    val badgeColor = if (isPublic) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    val badgeContent = if (isPublic) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
    val labelColor = if (isPublic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = CircleShape, color = badgeColor) {
                Box(modifier = Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tree),
                        contentDescription = null,
                        tint = badgeContent,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        if (isPublic) R.string.calendar_holiday_public_label
                        else R.string.calendar_holiday_commemoration_label
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = labelColor
                )
                Text(
                    text = stringResource(occurrence.holiday.nameRes),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(Modifier.width(8.dp))
            if (notificationsEnabled) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = stringResource(R.string.reminder_notify_me),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            } else {
                Text(
                    text = stringResource(R.string.reminder_off),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EventCard(
    event: EventEntity,
    day: LocalDate,
    occurrenceStart: LocalDate,
    today: LocalDate,
    locale: Locale,
    onClick: () -> Unit
) {
    val time = eventTime(event, day, occurrenceStart)
    val repeat = RepeatRules.normalize(event.repeatRule)
    val duration = ChronoUnit.DAYS.between(event.start(), event.end()).coerceAtLeast(0)
    val occurrenceEnd = occurrenceStart.plusDays(duration)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = time?.let { ReminderRules.formatTime(it) } ?: stringResource(R.string.event_all_day),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(68.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (event.notifyEnabled) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = stringResource(R.string.reminder_notify_me),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (event.note.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = event.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!occurrenceEnd.isEqual(occurrenceStart)) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(
                            R.string.calendar_until,
                            ForestDates.shortDate(occurrenceEnd, locale, includeYear = occurrenceEnd.year != today.year)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (repeat != RepeatRules.NONE) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = repeatLabel(repeat),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: TaskEntity,
    locale: Locale,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val repeat = RepeatRules.normalize(task.repeatRule)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = task.done, onCheckedChange = onToggle)
            Spacer(Modifier.width(2.dp))
            Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                    color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                val time = task.dueLocalTime()
                if (time != null) {
                    Text(
                        text = ReminderRules.formatTime(time),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (task.note.isNotBlank()) {
                    Text(
                        text = task.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (task.tag.isNotBlank() || repeat != RepeatRules.NONE) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (task.tag.isNotBlank()) TagBadge(task.tag)
                        if (repeat != RepeatRules.NONE) {
                            Text(
                                text = repeatLabel(repeat),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            if (task.notifyEnabled && !task.done) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = stringResource(R.string.reminder_notify_me),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private fun eventTime(event: EventEntity, day: LocalDate, occurrenceStart: LocalDate): LocalTime? {
    if (event.allDay) return null
    if (day != occurrenceStart) return null
    return event.startLocalTime()
}

fun eventTimeOnDay(event: EventEntity, day: LocalDate): LocalTime? {
    if (event.allDay) return null
    val occurrenceStart = RepeatRules.occurrenceStartForDay(
        event.start(),
        RepeatRules.normalize(event.repeatRule),
        event.end(),
        day
    ) ?: return null
    return eventTime(event, day, occurrenceStart)
}
