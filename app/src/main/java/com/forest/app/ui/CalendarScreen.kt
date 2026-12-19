@file:OptIn(ExperimentalMaterial3Api::class)

package com.forest.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forest.app.MainViewModel
import com.forest.app.R
import com.forest.app.data.AppSettings
import com.forest.app.data.EventEntity
import com.forest.app.data.HolidayPrefEntity
import com.forest.app.data.TaskEntity
import com.forest.app.domain.EventColors
import com.forest.app.domain.ForestDates
import com.forest.app.domain.HolidayKind
import com.forest.app.domain.HolidayOccurrence
import com.forest.app.domain.Holidays
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.ReminderSpec
import com.forest.app.domain.RepeatRules
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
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

private data class TileChip(val text: String, val colorKey: String?)

private const val HOLIDAY_DARK_GREEN = 0xFF0D2A1B
private const val HOLIDAY_LIGHT_GREEN = 0xFFE3F4E8
private const val DARK_SURFACE = 0xFF1C1C1E
private const val SUNDAY_RED = 0xFFFF453A
private const val LIGHT_SUNDAY_RED = 0xFFD93025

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
    onOpenMenu: () -> Unit,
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
    val weekMode = viewMode == "week"

    var showEventEditor by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<EventEntity?>(null) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var newEventDate by remember { mutableStateOf(today) }
    var detailHolidayId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailHolidayDate by rememberSaveable { mutableStateOf<String?>(null) }
    var showDayDetails by rememberSaveable { mutableStateOf(false) }
    var showMonthPicker by rememberSaveable { mutableStateOf(false) }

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

    fun jumpToToday() {
        displayedMonthText = currentMonth.toString()
        selectedDateText = today.toString()
    }

    LaunchedEffect(request?.id) {
        val req = request ?: return@LaunchedEffect
        // A new deep link replaces whatever sheet was open from an earlier visit.
        showEventEditor = false
        editingEvent = null
        editingTask = null
        detailHolidayId = null
        detailHolidayDate = null
        showDayDetails = false
        val date = req.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (date != null) {
            displayedMonthText = YearMonth.from(date).toString()
            selectedDateText = date.toString()
        }
        viewMode = when {
            req.agenda -> "agenda"
            req.week -> "week"
            else -> "month"
        }
        if (req.openNew) {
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

    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sundayColor = if (darkTheme) Color(SUNDAY_RED) else Color(LIGHT_SUNDAY_RED)

    val sundayFirst = settings.weekStart == AppSettings.WEEK_START_SUNDAY
    val selectedWeekStart = remember(selectedDate, sundayFirst) {
        selectedDate.minusDays(ForestDates.weekStartOffset(selectedDate.dayOfWeek, sundayFirst).toLong())
    }
    val selectedWeekEnd = selectedWeekStart.plusDays(6)
    val weekTitle = remember(selectedWeekStart, locale, today) {
        val start = ForestDates.shortDate(selectedWeekStart, locale, includeYear = selectedWeekStart.year != today.year)
        val end = ForestDates.shortDate(selectedWeekEnd, locale, includeYear = selectedWeekEnd.year != today.year)
        "$start – $end"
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

    val pillLabel = when {
        dayHolidays.isNotEmpty() -> stringResource(dayHolidays.first().holiday.nameRes)
        dayEvents.isNotEmpty() -> {
            val first = dayEvents.first()
            val startTime = eventTime(first.event, selectedDate, first.occurrenceStart)
            val duration = ChronoUnit.DAYS.between(first.event.start(), first.event.end()).coerceAtLeast(0)
            val occurrenceEnd = first.occurrenceStart.plusDays(duration)
            val endTime = if (!first.event.allDay && occurrenceEnd == selectedDate) first.event.endLocalTime() else null
            val timeText = when {
                startTime != null && endTime != null && first.occurrenceStart == selectedDate ->
                    "${ReminderRules.formatTime(startTime)}–${ReminderRules.formatTime(endTime)}"
                startTime != null -> ReminderRules.formatTime(startTime)
                endTime != null -> stringResource(R.string.calendar_until, ReminderRules.formatTime(endTime))
                else -> null
            }
            if (timeText != null) "$timeText ${first.event.title}" else first.event.title
        }
        dayTasks.isNotEmpty() -> {
            val first = dayTasks.firstOrNull { !it.done } ?: dayTasks.first()
            val time = first.dueLocalTime()?.let { ReminderRules.formatTime(it) }
            if (time != null) "$time ${first.title}" else first.title
        }
        else -> stringResource(R.string.calendar_no_plans_title)
    }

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

    val monthTitle = remember(displayedMonth, locale, today) {
        if (displayedMonth.year == today.year) {
            ForestDates.capitalize(displayedMonth.month.getDisplayName(TextStyle.FULL, locale), locale)
        } else {
            ForestDates.monthYear(displayedMonth, locale)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CalendarTopBar(
            title = when {
                agendaMode -> stringResource(R.string.calendar_view_agenda)
                weekMode -> weekTitle
                else -> monthTitle
            },
            today = today,
            darkTheme = darkTheme,
            onOpenMenu = onOpenMenu,
            onOpenSearch = onOpenSearch,
            onToday = {
                jumpToToday()
                if (agendaMode) viewMode = "month"
            },
            onPickMonth = if (agendaMode || weekMode) null else ({ showMonthPicker = true })
        )

        AnimatedContent(
            targetState = viewMode,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                val enter = fadeIn(tween(220)) + slideInVertically(
                    animationSpec = tween(Motion.ENTER_MS, easing = FastOutSlowInEasing),
                    initialOffsetY = { height -> height / 16 }
                )
                val exit = fadeOut(tween(Motion.QUICK_MS)) + slideOutVertically(
                    animationSpec = tween(Motion.EXIT_MS, easing = FastOutLinearInEasing),
                    targetOffsetY = { height -> -height / 16 }
                )
                (enter togetherWith exit).using(SizeTransform(clip = false))
            },
            label = "calendarMode"
        ) { mode ->
            if (mode == "agenda") {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (agendaDays.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    iconRes = R.drawable.ic_calendar,
                                    title = stringResource(R.string.calendar_agenda_empty_title),
                                    body = stringResource(R.string.calendar_agenda_empty_body),
                                    modifier = Modifier.animateItem()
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
                                        modifier = Modifier
                                            .animateItem()
                                            .padding(top = 8.dp, start = 4.dp)
                                    )
                                }
                                items(day.holidays, key = { "agenda-holiday-${day.date}-${it.holiday.id}" }) { occurrence ->
                                    val pref = holidayPrefs[occurrence.holiday.id]
                                    val spec = pref?.reminderSpec() ?: ReminderSpec(true, settings.defaultOffsets, settings.defaultTime)
                                    HolidayCard(
                                        occurrence = occurrence,
                                        notificationsEnabled = spec.enabled,
                                        modifier = Modifier.animateItem(),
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
                                        modifier = Modifier.animateItem(),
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
                                        modifier = Modifier.animateItem(),
                                        onToggle = { done -> viewModel.setTaskDone(task, done) },
                                        onClick = { editingTask = task }
                                    )
                                }
                            }
                        }
                    }

                    AnimatedFab(
                        visible = mode == "agenda",
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(20.dp)
                    ) {
                        ExtendedFloatingActionButton(
                            onClick = { openNewEvent() },
                            icon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text(stringResource(R.string.calendar_add_event)) },
                            shape = RoundedCornerShape(50),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            } else if (mode == "week") {
                Box(modifier = Modifier.fillMaxSize()) {
                    WeekView(
                        weekStart = selectedWeekStart,
                        events = events,
                        tasks = tasks,
                        holidayPrefs = holidayPrefs,
                        today = today,
                        locale = locale,
                        sundayColor = sundayColor,
                        onPrevWeek = {
                            val d = selectedDate.minusDays(7)
                            selectedDateText = d.toString()
                            displayedMonthText = YearMonth.from(d).toString()
                        },
                        onNextWeek = {
                            val d = selectedDate.plusDays(7)
                            selectedDateText = d.toString()
                            displayedMonthText = YearMonth.from(d).toString()
                        },
                        onOpenDay = { date ->
                            selectedDateText = date.toString()
                            displayedMonthText = YearMonth.from(date).toString()
                            showDayDetails = true
                        },
                        onToggleTask = { task, done -> viewModel.setTaskDone(task, done) },
                        modifier = Modifier.fillMaxSize()
                    )
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingEvent = null
                            newEventDate = selectedDate
                            showEventEditor = true
                        },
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
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    WeekdayHeader(locale = locale, sundayColor = sundayColor, sundayFirst = sundayFirst)

                    AnimatedContent(
                        targetState = displayedMonthText,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .pointerInput(displayedMonthText) {
                                var dragTotal = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { dragTotal = 0f },
                                    onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                                    onDragCancel = { dragTotal = 0f },
                                    onDragEnd = {
                                        if (dragTotal <= -72f) moveMonth(displayedMonth.plusMonths(1))
                                        else if (dragTotal >= 72f) moveMonth(displayedMonth.minusMonths(1))
                                    }
                                )
                            },
                        transitionSpec = {
                            val forward = YearMonth.parse(targetState) > YearMonth.parse(initialState)
                            val enter = slideInHorizontally(
                                animationSpec = tween(280, easing = FastOutSlowInEasing),
                                initialOffsetX = { width -> if (forward) width / 5 else -width / 5 }
                            ) + fadeIn(tween(220))
                            val exit = slideOutHorizontally(
                                animationSpec = tween(200, easing = FastOutLinearInEasing),
                                targetOffsetX = { width -> if (forward) -width / 5 else width / 5 }
                            ) + fadeOut(tween(160))
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        },
                        label = "monthGrid"
                    ) { monthText ->
                        MonthGrid(
                            monthText = monthText,
                            events = events,
                            tasks = tasks,
                            today = today,
                            selectedDate = selectedDate,
                            locale = locale,
                            darkTheme = darkTheme,
                            sundayColor = sundayColor,
                            sundayFirst = sundayFirst,
                            onDayClick = { date ->
                                if (date == selectedDate) {
                                    showDayDetails = true
                                } else {
                                    selectedDateText = date.toString()
                                    if (YearMonth.from(date) != displayedMonth) {
                                        displayedMonthText = YearMonth.from(date).toString()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    BottomAddPill(
                        label = pillLabel,
                        darkTheme = darkTheme,
                        onOpenDetails = { showDayDetails = true },
                        onAdd = { openNewEvent() },
                        modifier = Modifier.padding(start = 48.dp, end = 48.dp, top = 12.dp, bottom = 14.dp)
                    )
                }
            }
        }
    }

    if (showMonthPicker) {
        MonthPickerSheet(
            displayedMonth = displayedMonth,
            locale = locale,
            onDismiss = { showMonthPicker = false },
            onSelect = { month ->
                moveMonth(month)
                showMonthPicker = false
            }
        )
    }

    if (showDayDetails) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDayDetails = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ForestDates.capitalize(
                                selectedDate.dayOfWeek.getDisplayName(TextStyle.FULL, locale),
                                locale
                            ),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = ForestDates.fullDate(
                                date = selectedDate,
                                locale = locale,
                                includeYear = selectedDate.year != today.year,
                                includeWeekday = false
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            showDayDetails = false
                            openNewEvent()
                        }
                    ) {
                        Text(stringResource(R.string.calendar_add_event))
                    }
                }

                if (dayHolidays.isEmpty() && dayEvents.isEmpty() && dayTasks.isEmpty()) {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_tree,
                        title = stringResource(R.string.calendar_no_plans_title),
                        body = stringResource(R.string.calendar_no_plans_body)
                    )
                } else {
                    dayHolidays.forEach { occurrence ->
                        val pref = holidayPrefs[occurrence.holiday.id]
                        val spec = pref?.reminderSpec() ?: ReminderSpec(true, settings.defaultOffsets, settings.defaultTime)
                        HolidayCard(
                            occurrence = occurrence,
                            notificationsEnabled = spec.enabled,
                            onClick = {
                                showDayDetails = false
                                detailHolidayId = occurrence.holiday.id
                                detailHolidayDate = occurrence.date.toString()
                            }
                        )
                    }
                    dayEvents.forEach { item ->
                        EventCard(
                            event = item.event,
                            day = selectedDate,
                            occurrenceStart = item.occurrenceStart,
                            today = today,
                            locale = locale,
                            onClick = {
                                showDayDetails = false
                                editingEvent = item.event
                                showEventEditor = true
                            }
                        )
                    }
                    dayTasks.forEach { task ->
                        TaskCard(
                            task = task,
                            locale = locale,
                            onToggle = { done -> viewModel.setTaskDone(task, done) },
                            onClick = {
                                showDayDetails = false
                                editingTask = task
                            }
                        )
                    }
                }
            }
        }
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
private fun WeekView(
    weekStart: LocalDate,
    events: List<EventEntity>,
    tasks: List<TaskEntity>,
    holidayPrefs: Map<String, HolidayPrefEntity>,
    today: LocalDate,
    locale: Locale,
    sundayColor: Color,
    onPrevWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onToggleTask: (TaskEntity, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val weekDays = remember(weekStart) { (0..6).map { weekStart.plusDays(it.toLong()) } }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevWeek) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.calendar_week_prev),
                        modifier = Modifier.size(28.dp)
                    )
                }
                Surface(
                    onClick = { onOpenDay(today) },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = stringResource(R.string.action_today),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onNextWeek) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.calendar_week_next),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
        items(weekDays, key = { it }) { date ->
            val holidays = Holidays.onDate(date)
            val dayEvents = events.mapNotNull { event ->
                val rule = RepeatRules.normalize(event.repeatRule)
                RepeatRules.occurrenceStartForDay(event.start(), rule, event.end(), date)
                    ?.let { DayEvent(event, it) }
            }.sortedWith(
                compareBy(
                    { eventTime(it.event, date, it.occurrenceStart)?.toString() ?: "" },
                    { it.event.title.lowercase(locale) }
                )
            )
            val dayTasks = tasks.filter { it.due() == date }
                .sortedWith(compareBy({ it.done }, { it.dueTime ?: "" }, { it.title.lowercase(locale) }))
            val dayLabelColor = if (date.dayOfWeek == DayOfWeek.SUNDAY) sundayColor else MaterialTheme.colorScheme.onSurface
            Surface(
                onClick = { onOpenDay(date) },
                shape = RoundedCornerShape(24.dp),
                color = if (date == today) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
                else MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = ForestDates.capitalize(
                                date.dayOfWeek.getDisplayName(TextStyle.FULL, locale),
                                locale
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = dayLabelColor,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ForestDates.shortDate(date, locale, includeYear = date.year != today.year),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (holidays.isEmpty() && dayEvents.isEmpty() && dayTasks.isEmpty()) {
                        Text(
                            text = stringResource(R.string.calendar_day_no_plans),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    } else {
                        holidays.forEach { occurrence ->
                            Row(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(occurrence.holiday.nameRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        dayEvents.forEach { item ->
                            val custom = EventColors.argb(item.event.color)?.let { Color(it) }
                            val accent = custom ?: MaterialTheme.colorScheme.primary
                            val time = eventTime(item.event, date, item.occurrenceStart)
                            Row(
                                modifier = Modifier.padding(top = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(16.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(accent)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = time?.let { ReminderRules.formatTime(it) }
                                        ?: stringResource(R.string.event_all_day),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    modifier = Modifier.width(58.dp)
                                )
                                Text(
                                    text = item.event.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        dayTasks.forEach { task ->
                            Row(
                                modifier = Modifier.padding(top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = task.done,
                                    onCheckedChange = { done -> onToggleTask(task, done) },
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                                    color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarTopBar(
    title: String,
    today: LocalDate,
    darkTheme: Boolean,
    onOpenMenu: () -> Unit,
    onOpenSearch: () -> Unit,
    onToday: () -> Unit,
    onPickMonth: (() -> Unit)?
) {
    val iconColor = MaterialTheme.colorScheme.onSurface
    val outlineColor = if (darkTheme) Color.White.copy(alpha = 0.85f) else Color(0xFF1C1C1E)
    val todayDescription = stringResource(R.string.calendar_today_desc)
    val pickMonthDescription = stringResource(R.string.calendar_pick_month)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onOpenMenu) {
            Icon(
                imageVector = Icons.Default.Menu,
                contentDescription = stringResource(R.string.menu_open_desc),
                tint = iconColor,
                modifier = Modifier.size(28.dp)
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onPickMonth != null) {
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onPickMonth)
                            .semantics { contentDescription = "$title · $pickMonthDescription" }
                    } else {
                        Modifier
                    }
                )
                .padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = iconColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (onPickMonth != null) {
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        IconButton(onClick = onOpenSearch) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.search_open_desc),
                tint = iconColor,
                modifier = Modifier.size(27.dp)
            )
        }
        Surface(
            onClick = onToday,
            shape = RoundedCornerShape(8.dp),
            color = Color.Transparent,
            border = BorderStroke(1.3.dp, outlineColor),
            modifier = Modifier
                .size(36.dp)
                .semantics { contentDescription = todayDescription }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = today.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = iconColor
                )
            }
        }
    }
}

private const val PICKER_YEAR_MIN = 1900
private const val PICKER_YEAR_MAX = 2100

@Composable
private fun MonthPickerSheet(
    displayedMonth: YearMonth,
    locale: Locale,
    onDismiss: () -> Unit,
    onSelect: (YearMonth) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickerYear by remember(displayedMonth) { mutableStateOf(displayedMonth.year) }
    var showYearDialog by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { pickerYear = (pickerYear - 1).coerceAtLeast(PICKER_YEAR_MIN) }) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.calendar_prev_year),
                        modifier = Modifier.size(28.dp)
                    )
                }
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { showYearDialog = true },
                        shape = RoundedCornerShape(50),
                        color = Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = pickerYear.toString(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = stringResource(R.string.calendar_pick_year),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
                IconButton(onClick = { pickerYear = (pickerYear + 1).coerceAtMost(PICKER_YEAR_MAX) }) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.calendar_next_year),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            for (row in 0..2) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (column in 0..3) {
                        val month = Month.of(row * 4 + column + 1)
                        val yearMonth = YearMonth.of(pickerYear, month)
                        val isSelected = yearMonth == YearMonth.of(pickerYear, displayedMonth.month)
                        val label = month.getDisplayName(TextStyle.SHORT, locale)
                            .uppercase(locale)
                            .trimEnd('.')
                        Surface(
                            onClick = { onSelect(yearMonth) },
                            shape = CircleShape,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (row < 2) Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showYearDialog) {
        val years = remember { (PICKER_YEAR_MIN..PICKER_YEAR_MAX).toList() }
        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = (pickerYear - PICKER_YEAR_MIN - 2).coerceAtLeast(0)
        )
        AlertDialog(
            onDismissRequest = { showYearDialog = false },
            title = { Text(stringResource(R.string.calendar_pick_year)) },
            text = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.height(320.dp)
                ) {
                    items(years, key = { it }) { year ->
                        val selected = year == pickerYear
                        Text(
                            text = year.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pickerYear = year
                                    showYearDialog = false
                                }
                                .padding(vertical = 12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showYearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun WeekdayHeader(locale: Locale, sundayColor: Color, sundayFirst: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ForestDates.weekDays(sundayFirst).forEach { weekday ->
            val isSunday = weekday == DayOfWeek.SUNDAY
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = ForestDates.weekdayNarrow(weekday, locale).uppercase(locale),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isSunday) sundayColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                )
            }
        }
    }
}

@Composable
private fun MonthGrid(
    monthText: String,
    events: List<EventEntity>,
    tasks: List<TaskEntity>,
    today: LocalDate,
    selectedDate: LocalDate,
    locale: Locale,
    darkTheme: Boolean,
    sundayColor: Color,
    sundayFirst: Boolean,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val month = remember(monthText) { YearMonth.parse(monthText) }
    val first = remember(monthText) { month.atDay(1) }
    val gridStart = remember(monthText, sundayFirst) { ForestDates.monthGridStart(first, sundayFirst) }
    val weeksCount = remember(monthText, sundayFirst) {
        val offset = ForestDates.weekStartOffset(first.dayOfWeek, sundayFirst)
        (offset + month.lengthOfMonth() + 6) / 7
    }
    val gridDays = remember(monthText, sundayFirst) {
        (0 until weeksCount * 7).map { gridStart.plusDays(it.toLong()) }
    }
    val gridEnd = remember(monthText, sundayFirst) { gridStart.plusDays((weeksCount * 7 - 1).toLong()) }
    val holidaysByDate = remember(monthText, sundayFirst) {
        Holidays.occurrences(gridStart, gridEnd).groupBy { it.date }
    }
    val eventsByDate = remember(events, monthText, sundayFirst) {
        val map = mutableMapOf<LocalDate, MutableList<DayEvent>>()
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
                    map.getOrPut(day) { mutableListOf() } += DayEvent(event, occurrenceStart)
                    day = day.plusDays(1)
                }
            }
        }
        map
    }
    val tasksByDate = remember(tasks, monthText, sundayFirst) {
        tasks.filter { !it.done && !it.due().isBefore(gridStart) && !it.due().isAfter(gridEnd) }
            .groupBy { it.due() }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (row in 0 until weeksCount) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (column in 0..6) {
                    val date = gridDays[row * 7 + column]
                    DayTile(
                        date = date,
                        inMonth = YearMonth.from(date) == month,
                        isToday = date == today,
                        isSelected = date == selectedDate,
                        holidays = holidaysByDate[date].orEmpty(),
                        events = eventsByDate[date].orEmpty(),
                        tasks = tasksByDate[date].orEmpty(),
                        locale = locale,
                        darkTheme = darkTheme,
                        sundayColor = sundayColor,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { onDayClick(date) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DayTile(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    holidays: List<HolidayOccurrence>,
    events: List<DayEvent>,
    tasks: List<TaskEntity>,
    locale: Locale,
    darkTheme: Boolean,
    sundayColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val holidayBg = if (darkTheme) Color(HOLIDAY_DARK_GREEN) else Color(HOLIDAY_LIGHT_GREEN)
    val cellBg = if (holidays.isNotEmpty()) holidayBg else MaterialTheme.colorScheme.surfaceContainerLow
    val background = if (inMonth) cellBg else cellBg.copy(alpha = 0.5f)
    val selectedBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (inMonth) 0.55f else 0.28f)
    val animatedBackground by animateColorAsState(
        targetValue = if (isSelected && holidays.isEmpty()) selectedBg else background,
        animationSpec = tween(220),
        label = "dayBackground"
    )
    val animatedBorder by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(200),
        label = "dayBorder"
    )
    val shape = RoundedCornerShape(12.dp)
    val todayPillBg = if (darkTheme) Color.White else Color(0xFF1C1C1E)
    val todayPillText = if (darkTheme) Color.Black else Color.White
    val isSunday = date.dayOfWeek == DayOfWeek.SUNDAY
    val numberColor = when {
        isToday -> todayPillText
        isSunday -> sundayColor.copy(alpha = if (inMonth) 1f else 0.35f)
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = if (inMonth) 1f else 0.35f)
    }

    val holidayNames = holidays.map { stringResource(it.holiday.nameRes) }
    val chips = buildList {
        holidayNames.forEach { add(TileChip(it, null)) }
        events.sortedWith(
            compareBy(
                { eventTime(it.event, date, it.occurrenceStart)?.toString() ?: "" },
                { it.event.title.lowercase(locale) }
            )
        ).forEach { item ->
            val time = eventTime(item.event, date, item.occurrenceStart)?.let { ReminderRules.formatTime(it) }
            add(TileChip(if (time != null) "$time ${item.event.title}" else item.event.title, item.event.color))
        }
        tasks.sortedWith(compareBy({ it.dueTime ?: "" }, { it.title.lowercase(locale) })).forEach { task ->
            val time = task.dueLocalTime()?.let { ReminderRules.formatTime(it) }
            add(TileChip(if (time != null) "$time ${task.title}" else task.title, null))
        }
    }
    val description = buildString {
        append(ForestDates.weekdayDate(date, locale))
        if (holidayNames.isNotEmpty()) append(" · ").append(holidayNames.joinToString(", "))
        if (chips.size > holidayNames.size) append(" · ").append((chips.size - holidayNames.size).toString())
    }
    val chipBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (inMonth) 1f else 0.38f)
    val chipText = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = if (inMonth) 1f else 0.45f)

    Column(
        modifier = modifier
            .clip(shape)
            .background(animatedBackground)
            .border(1.5.dp, animatedBorder, shape)
            .clickable(onClick = onClick)
            .semantics {
                selected = isSelected
                contentDescription = description
            }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isToday) {
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = todayPillBg,
                contentColor = todayPillText
            ) {
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        } else {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                color = numberColor
            )
        }
        Spacer(Modifier.height(5.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            chips.take(2).forEach { chip ->
                val custom = EventColors.argb(chip.colorKey)?.let { Color(it) }
                val bg = if (custom != null) custom.copy(alpha = if (inMonth) 0.28f else 0.14f) else chipBg
                val fg = if (custom != null) (
                    if (inMonth) custom else custom.copy(alpha = 0.45f)
                ) else chipText
                Text(
                    text = chip.text,
                    color = fg,
                    fontSize = 10.sp,
                    lineHeight = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(bg)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            if (chips.size > 2) {
                Text(
                    text = "+${chips.size - 2}",
                    color = chipText,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomAddPill(
    label: String,
    darkTheme: Boolean,
    onOpenDetails: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pillColor = if (darkTheme) Color(DARK_SURFACE) else MaterialTheme.colorScheme.surfaceContainerHigh
    val contentColor = MaterialTheme.colorScheme.onSurface
    val detailsDescription = stringResource(R.string.calendar_day_details_desc)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(50))
            .background(pillColor)
            .clickable(onClick = onOpenDetails)
            .semantics {
                contentDescription = "$label · $detailsDescription"
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(start = 22.dp, end = 4.dp)
        ) {
            AnimatedContent(
                targetState = label,
                transitionSpec = {
                    val enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { height -> height / 2 }
                    val exit = fadeOut(tween(120)) + slideOutVertically(tween(140)) { height -> -height / 2 }
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                contentAlignment = Alignment.CenterStart,
                label = "pillLabel"
            ) { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        IconButton(
            onClick = onAdd,
            modifier = Modifier.size(58.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.calendar_add_event),
                tint = contentColor,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun HolidayCard(
    occurrence: HolidayOccurrence,
    notificationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isPublic = occurrence.holiday.kind == HolidayKind.PUBLIC
    val badgeColor = if (isPublic) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    val badgeContent = if (isPublic) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
    val labelColor = if (isPublic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val time = eventTime(event, day, occurrenceStart)
    val repeat = RepeatRules.normalize(event.repeatRule)
    val duration = ChronoUnit.DAYS.between(event.start(), event.end()).coerceAtLeast(0)
    val occurrenceEnd = occurrenceStart.plusDays(duration)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            val customColor = EventColors.argb(event.color)?.let { Color(it) }
            if (customColor != null) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .width(4.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(50))
                        .background(customColor)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = time?.let { ReminderRules.formatTime(it) } ?: stringResource(R.string.event_all_day),
                style = MaterialTheme.typography.labelLarge,
                color = customColor ?: MaterialTheme.colorScheme.primary,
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
                val endsAnotherDay = !occurrenceEnd.isEqual(occurrenceStart)
                val endClock = if (!event.allDay) event.endLocalTime() else null
                val untilText = when {
                    endsAnotherDay && endClock != null -> {
                        val dateText = ForestDates.shortDate(occurrenceEnd, locale, includeYear = occurrenceEnd.year != today.year)
                        "$dateText · ${ReminderRules.formatTime(endClock)}"
                    }
                    endsAnotherDay -> ForestDates.shortDate(occurrenceEnd, locale, includeYear = occurrenceEnd.year != today.year)
                    endClock != null -> ReminderRules.formatTime(endClock)
                    else -> null
                }
                if (untilText != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.calendar_until, untilText),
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
    modifier: Modifier = Modifier,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val repeat = RepeatRules.normalize(task.repeatRule)
    val titleColor by animateColorAsState(
        targetValue = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(220),
        label = "taskTitleColor"
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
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
                    color = titleColor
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
