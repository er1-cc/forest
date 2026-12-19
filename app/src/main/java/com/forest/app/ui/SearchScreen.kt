package com.forest.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forest.app.R
import com.forest.app.data.EventEntity
import com.forest.app.data.LocaleHelper
import com.forest.app.data.NoteEntity
import com.forest.app.data.TaskEntity
import com.forest.app.domain.ForestDates
import com.forest.app.domain.Holidays
import com.forest.app.domain.RepeatRules
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private enum class HitType { EVENT, TASK, NOTE, HOLIDAY }

private data class SearchHit(
    val type: HitType,
    val id: Long = 0,
    val holidayId: String? = null,
    val date: LocalDate,
    val title: String,
    val subtitle: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    events: List<EventEntity>,
    tasks: List<TaskEntity>,
    notes: List<NoteEntity>,
    onClose: () -> Unit,
    onOpenEvent: (Long) -> Unit,
    onOpenTask: (Long) -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenHoliday: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val locale = currentLocale()
    val today = rememberToday()
    val localized = remember(context) { LocaleHelper.localized(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var typeFilter by rememberSaveable { mutableStateOf("all") }
    var dateFilter by rememberSaveable { mutableStateOf("any") }
    val focusRequester = remember { FocusRequester() }

    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val needle = query.trim()
    val labelEvent = stringResource(R.string.search_type_event)
    val labelTask = stringResource(R.string.search_type_task)
    val labelNote = stringResource(R.string.search_type_note)
    val labelHoliday = stringResource(R.string.search_type_holiday)
    val untitled = stringResource(R.string.notes_untitled)
    val dayOffLabel = stringResource(R.string.calendar_holiday_public_label)
    val commemorationLabel = stringResource(R.string.calendar_holiday_commemoration_label)

    val hits = remember(needle, events, tasks, notes, today, locale, localized) {
        if (needle.isEmpty()) return@remember emptyList()

        val result = mutableListOf<SearchHit>()

        events.forEach { event ->
            val matches = event.title.contains(needle, true) || event.note.contains(needle, true)
            if (matches) {
                val rule = RepeatRules.normalize(event.repeatRule)
                val date = if (rule == RepeatRules.NONE) event.start()
                else RepeatRules.nextOnOrAfter(event.start(), rule, today)
                val repeatText = if (rule != RepeatRules.NONE) {
                    repeatLabel(localized, rule)
                } else ""
                val subtitle = listOf(event.note.trim(), repeatText).filter { it.isNotBlank() }.joinToString(" · ")
                result += SearchHit(
                    type = HitType.EVENT,
                    id = event.id,
                    date = date,
                    title = event.title,
                    subtitle = subtitle.ifBlank { labelEvent }
                )
            }
        }

        tasks.forEach { task ->
            val matches = task.title.contains(needle, true) ||
                task.note.contains(needle, true) ||
                task.tag.contains(needle, true)
            if (matches) {
                val subtitle = listOf(task.note.trim(), task.tag.trim())
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                result += SearchHit(
                    type = HitType.TASK,
                    id = task.id,
                    date = task.due(),
                    title = task.title,
                    subtitle = subtitle.ifBlank { labelTask }
                )
            }
        }

        notes.forEach { note ->
            val matches = note.title.contains(needle, true) ||
                note.body.contains(needle, true) ||
                note.tag.contains(needle, true)
            if (matches) {
                val updated = Instant.ofEpochMilli(note.updatedAt).atZone(ZoneId.systemDefault()).toLocalDate()
                val subtitle = buildList {
                    if (note.tag.isNotBlank()) add(note.tag.trim())
                    val snippet = searchSnippet(note.body)
                    if (snippet.isNotBlank()) add(snippet)
                }.joinToString(" · ")
                result += SearchHit(
                    type = HitType.NOTE,
                    id = note.id,
                    date = updated,
                    title = note.title.ifBlank { untitled },
                    subtitle = subtitle.ifBlank { labelNote }
                )
            }
        }

        Holidays.all.forEach { holiday ->
            val name = localized.getString(holiday.nameRes)
            if (name.contains(needle, true)) {
                val occurrence = Holidays.nextOccurrence(holiday.id, today, maxYearsAhead = 3)
                if (occurrence != null) {
                    val kindLabel = if (holiday.kind == com.forest.app.domain.HolidayKind.PUBLIC) dayOffLabel
                    else commemorationLabel
                    result += SearchHit(
                        type = HitType.HOLIDAY,
                        holidayId = holiday.id,
                        date = occurrence.date,
                        title = name,
                        subtitle = kindLabel
                    )
                }
            }
        }

        result.sortedWith(compareBy({ it.date }, { it.type.ordinal }, { it.title.lowercase(locale) }))
    }

    val visibleHits = remember(hits, typeFilter, dateFilter, today) {
        hits.filter { hit ->
            val typeOk = when (typeFilter) {
                "event" -> hit.type == HitType.EVENT
                "task" -> hit.type == HitType.TASK
                "note" -> hit.type == HitType.NOTE
                "holiday" -> hit.type == HitType.HOLIDAY
                else -> true
            }
            val dateOk = when (dateFilter) {
                "upcoming" -> !hit.date.isBefore(today)
                "past" -> hit.date.isBefore(today)
                else -> true
            }
            typeOk && dateOk
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = stringResource(R.string.action_back)
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.action_close))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
            )
        }

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val types = listOf(
                "all" to R.string.search_filter_all,
                "event" to R.string.search_filter_events,
                "task" to R.string.search_filter_tasks,
                "note" to R.string.search_filter_notes,
                "holiday" to R.string.search_filter_holidays
            )
            types.forEach { (key, labelRes) ->
                FilterChip(
                    selected = typeFilter == key,
                    onClick = { typeFilter = key },
                    label = { Text(stringResource(labelRes)) }
                )
            }
            val dates = listOf(
                "any" to R.string.search_filter_any_date,
                "upcoming" to R.string.search_filter_upcoming,
                "past" to R.string.search_filter_past
            )
            dates.forEach { (key, labelRes) ->
                FilterChip(
                    selected = dateFilter == key,
                    onClick = { dateFilter = key },
                    label = { Text(stringResource(labelRes)) }
                )
            }
        }
        Spacer(Modifier.width(4.dp))

        val searchMode = when {
            needle.isEmpty() -> 0
            visibleHits.isEmpty() -> 1
            else -> 2
        }
        AnimatedContent(
            targetState = searchMode,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                fadeIn(tween(220)) togetherWith fadeOut(tween(140))
            },
            label = "searchResults"
        ) { mode ->
            when (mode) {
                0 -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_tree,
                        title = stringResource(R.string.search_empty_title),
                        body = stringResource(R.string.search_empty_body),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                1 -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_tree,
                        title = stringResource(R.string.search_no_results_title),
                        body = stringResource(R.string.search_no_results_body),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        visibleHits,
                        key = { "${it.type}-${it.id}-${it.holidayId}-${it.date}" }
                    ) { hit ->
                        SearchHitCard(
                            hit = hit,
                            locale = locale,
                            today = today,
                            typeLabel = when (hit.type) {
                                HitType.EVENT -> labelEvent
                                HitType.TASK -> labelTask
                                HitType.NOTE -> labelNote
                                HitType.HOLIDAY -> labelHoliday
                            },
                            modifier = Modifier.animateItem(),
                            onClick = {
                                when (hit.type) {
                                    HitType.EVENT -> onOpenEvent(hit.id)
                                    HitType.TASK -> onOpenTask(hit.id)
                                    HitType.NOTE -> onOpenNote(hit.id)
                                    HitType.HOLIDAY -> hit.holidayId?.let { onOpenHoliday(it, hit.date.toString()) }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchHitCard(
    hit: SearchHit,
    locale: Locale,
    today: LocalDate,
    typeLabel: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = hit.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (hit.subtitle.isNotBlank()) {
                    Text(
                        text = hit.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = ForestDates.fullDate(
                    date = hit.date,
                    locale = locale,
                    includeYear = hit.date.year != today.year,
                    includeWeekday = false
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun searchSnippet(body: String): String {
    return body.split('\n').joinToString(" ") { raw ->
        val line = raw.trim()
        when {
            line.startsWith("- [x] ") || line.startsWith("- [X] ") -> line.substring(6)
            line.startsWith("- [ ] ") -> line.substring(6)
            line.startsWith("- ") -> line.substring(2)
            line.startsWith("* ") -> line.substring(2)
            else -> line
        }
    }.replace("**", "").trim()
}
