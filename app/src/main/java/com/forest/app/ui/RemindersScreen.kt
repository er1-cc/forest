package com.forest.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.forest.app.MainViewModel
import com.forest.app.R
import com.forest.app.data.AppSettings
import com.forest.app.data.TaskEntity
import com.forest.app.domain.ForestDates
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.RepeatRules
import java.time.LocalDate
import java.util.Locale

@Composable
fun RemindersScreen(
    viewModel: MainViewModel,
    tasks: List<TaskEntity>,
    settings: AppSettings,
    requestTaskId: Long?,
    newTaskNonce: Long?,
    onRequestConsumed: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = rememberToday()
    val locale = currentLocale()
    var showEditor by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(requestTaskId, newTaskNonce) {
        if (requestTaskId != null) {
            val task = tasks.firstOrNull { it.id == requestTaskId }
            if (task != null) {
                editingTask = task
                showEditor = true
            }
            onRequestConsumed()
        } else if (newTaskNonce != null) {
            editingTask = null
            showEditor = true
            onRequestConsumed()
        }
    }

    val allTags = remember(tasks) {
        tasks.map { it.tag.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it })
    }
    LaunchedEffect(allTags, selectedTag) {
        if (selectedTag != null && selectedTag !in allTags) selectedTag = null
    }
    val visibleTasks = if (selectedTag == null) tasks else tasks.filter { it.tag.trim() == selectedTag }

    val openTasks = visibleTasks.filter { !it.done }.sortedWith(
        compareBy({ it.dueDate }, { it.dueTime ?: "" }, { it.title.lowercase(locale) })
    )
    val doneTasks = visibleTasks.filter { it.done }.sortedWith(
        compareByDescending<TaskEntity> { it.completedAt ?: it.updatedAt }.thenBy { it.title.lowercase(locale) }
    )

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenMenu) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = stringResource(R.string.menu_open_desc)
                            )
                        }
                        Text(
                            text = stringResource(R.string.nav_reminders),
                            style = MaterialTheme.typography.headlineLarge,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onOpenSearch) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.search_open_desc)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.reminders_open_count, openTasks.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (allTags.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedTag == null,
                            onClick = { selectedTag = null },
                            label = { Text(stringResource(R.string.tag_all)) },
                            leadingIcon = if (selectedTag == null) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null
                        )
                        allTags.forEach { tag ->
                            FilterChip(
                                selected = selectedTag == tag,
                                onClick = { selectedTag = if (selectedTag == tag) null else tag },
                                label = { Text(tag) },
                                leadingIcon = if (selectedTag == tag) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                } else null
                            )
                        }
                    }
                }
            }

            if (openTasks.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.reminders_open), Modifier.padding(top = 4.dp)) }
                items(openTasks, key = { "open-${it.id}" }) { task ->
                    TaskListCard(
                        task = task,
                        today = today,
                        locale = locale,
                        modifier = Modifier.animateItem(),
                        onToggle = { done -> viewModel.setTaskDone(task, done) },
                        onClick = {
                            editingTask = task
                            showEditor = true
                        }
                    )
                }
            } else {
                item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_reminder,
                        title = stringResource(R.string.reminders_empty_title),
                        body = stringResource(R.string.reminders_empty_body),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }

            if (doneTasks.isNotEmpty()) {
                item {
                    SectionTitle(
                        text = stringResource(R.string.reminders_done),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(doneTasks, key = { "done-${it.id}" }) { task ->
                    TaskListCard(
                        task = task,
                        today = today,
                        locale = locale,
                        modifier = Modifier.animateItem(),
                        onToggle = { done -> viewModel.setTaskDone(task, done) },
                        onClick = {
                            editingTask = task
                            showEditor = true
                        }
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                editingTask = null
                showEditor = true
            },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.reminder_new)) },
            shape = RoundedCornerShape(50),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        )
    }

    if (showEditor) {
        TaskEditorSheet(
            initial = editingTask,
            defaultDate = today,
            defaultOffsets = "h0",
            defaultTime = settings.defaultTime,
            onDismiss = {
                showEditor = false
                editingTask = null
            },
            onSave = { task ->
                viewModel.saveTask(task)
                editingTask = null
            },
            onDelete = { task -> viewModel.deleteTask(task) }
        )
    }
}

@Composable
private fun TaskListCard(
    task: TaskEntity,
    today: LocalDate,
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
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = task.done, onCheckedChange = onToggle)
            Spacer(Modifier.width(2.dp))
            Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (task.done) TextDecoration.LineThrough else null,
                    color = titleColor
                )
                Spacer(Modifier.height(1.dp))
                val dueText = ForestDates.shortDate(
                    date = task.due(),
                    locale = locale,
                    includeYear = task.due().year != today.year
                )
                val time = task.dueLocalTime()
                Text(
                    text = if (time != null) "$dueText · ${ReminderRules.formatTime(time)}" else dueText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (task.note.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = task.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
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
            Spacer(Modifier.width(8.dp))
            if (!task.done) {
                if (task.notifyEnabled) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = stringResource(R.string.reminder_notify_me),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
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
}
