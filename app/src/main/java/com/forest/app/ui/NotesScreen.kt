package com.forest.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.forest.app.MainViewModel
import com.forest.app.R
import com.forest.app.data.NoteEntity
import com.forest.app.domain.ForestDates
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@Composable
fun NotesScreen(
    viewModel: MainViewModel,
    notes: List<NoteEntity>,
    requestNoteId: Long?,
    onRequestConsumed: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingNoteId by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedTag by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(requestNoteId) {
        val id = requestNoteId ?: return@LaunchedEffect
        editingNoteId = id
        onRequestConsumed()
    }

    val editingId = editingNoteId
    if (editingId != null) {
        val note = notes.firstOrNull { it.id == editingId }
        if (note == null) {
            LaunchedEffect(editingId, notes) {
                delay(1500)
                if (notes.none { it.id == editingId }) editingNoteId = null
            }
            return
        }
        NoteEditor(
            note = note,
            viewModel = viewModel,
            onBack = { editingNoteId = null },
            onOpenDay = onOpenDay
        )
        return
    }

    val locale = currentLocale()
    val today = rememberToday()
    val allTags = remember(notes) {
        notes.map { it.tag.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it })
    }
    LaunchedEffect(allTags, selectedTag) {
        if (selectedTag != null && selectedTag !in allTags) selectedTag = null
    }
    val needle = query.trim()
    val filtered = notes.filter { note ->
        val matchesQuery = needle.isEmpty() ||
            note.title.contains(needle, ignoreCase = true) ||
            note.body.contains(needle, ignoreCase = true) ||
            note.tag.contains(needle, ignoreCase = true)
        val matchesTag = selectedTag == null || note.tag.trim() == selectedTag
        matchesQuery && matchesTag
    }
    val currentYear = today.year

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenMenu) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = stringResource(R.string.menu_open_desc)
                        )
                    }
                    Text(
                        text = stringResource(R.string.nav_notes),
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
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.notes_search)) },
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
                    modifier = Modifier.fillMaxWidth()
                )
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

            when {
                notes.isEmpty() -> item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_note,
                        title = stringResource(R.string.notes_empty_title),
                        body = stringResource(R.string.notes_empty_body),
                        modifier = Modifier
                            .animateItem()
                            .padding(top = 6.dp)
                    )
                }
                filtered.isEmpty() -> item {
                    EmptyStateCard(
                        iconRes = R.drawable.ic_note,
                        title = stringResource(R.string.notes_no_results_title),
                        body = stringResource(R.string.notes_no_results_body),
                        modifier = Modifier
                            .animateItem()
                            .padding(top = 6.dp)
                    )
                }
                else -> items(filtered, key = { it.id }) { note ->
                    NoteCard(
                        note = note,
                        locale = locale,
                        currentYear = currentYear,
                        modifier = Modifier.animateItem(),
                        onClick = { editingNoteId = note.id }
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = {
                viewModel.createNote { id -> editingNoteId = id }
            },
            icon = { Icon(Icons.Default.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.notes_new)) },
            shape = RoundedCornerShape(50),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        )
    }
}

@Composable
private fun NoteCard(
    note: NoteEntity,
    locale: Locale,
    currentYear: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val updated = Instant.ofEpochMilli(note.updatedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    val snippet = noteSnippet(note.body, locale)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = note.title.ifBlank { stringResource(R.string.notes_untitled) },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (note.title.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (note.pinned) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = stringResource(R.string.notes_pin_indicator),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (note.tag.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                TagBadge(note.tag)
            }
            if (snippet.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = ForestDates.shortDate(updated, locale, includeYear = updated.year != currentYear),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

private fun noteSnippet(body: String, locale: Locale): String {
    val datePattern = Regex("""\[\[(\d{4}-\d{2}-\d{2})\]\]""")
    val withDates = datePattern.replace(body) { match ->
        val date = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
        if (date != null) ForestDates.shortDate(date, locale, includeYear = true) else match.value
    }
    return withDates.split('\n').joinToString(" ") { raw ->
        val line = raw.trim()
        when {
            line.startsWith("- [x] ") || line.startsWith("- [X] ") -> "☑ " + line.substring(6)
            line.startsWith("- [ ] ") -> "☐ " + line.substring(6)
            line.startsWith("- ") -> "• " + line.substring(2)
            line.startsWith("* ") -> "• " + line.substring(2)
            else -> line
        }
    }.replace("**", "").trim()
}

@Composable
private fun NoteEditor(
    note: NoteEntity,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenDay: (LocalDate) -> Unit
) {
    val context = LocalContext.current
    val locale = currentLocale()
    var title by remember(note.id) { mutableStateOf(note.title) }
    var bodyValue by remember(note.id) { mutableStateOf(TextFieldValue(note.body)) }
    val body = bodyValue.text
    var pinned by remember(note.id) { mutableStateOf(note.pinned) }
    var tag by remember(note.id) { mutableStateOf(note.tag) }
    var preview by remember(note.id) { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    fun closeEditor() {
        if (title.isBlank() && body.isBlank()) {
            viewModel.deleteNote(note.id, undoable = false)
        } else {
            viewModel.saveNote(note.id, title, body, pinned, tag)
        }
        onBack()
    }

    fun insertText(token: String) {
        val text = bodyValue.text
        val start = minOf(bodyValue.selection.start, bodyValue.selection.end).coerceIn(0, text.length)
        val end = maxOf(bodyValue.selection.start, bodyValue.selection.end).coerceIn(0, text.length)
        val newText = text.replaceRange(start, end, token)
        bodyValue = TextFieldValue(newText, TextRange(start + token.length))
    }

    fun insertAtLineStart(marker: String) {
        val text = bodyValue.text
        val cursor = bodyValue.selection.start.coerceIn(0, text.length)
        val newlineBefore = if (cursor == 0) -1 else text.lastIndexOf('\n', cursor - 1)
        val lineStart = newlineBefore + 1
        if (text.startsWith(marker, lineStart)) return
        val newText = text.substring(0, lineStart) + marker + text.substring(lineStart)
        bodyValue = TextFieldValue(newText, TextRange(cursor + marker.length))
    }

    fun applyBold() {
        val text = bodyValue.text
        val start = minOf(bodyValue.selection.start, bodyValue.selection.end).coerceIn(0, text.length)
        val end = maxOf(bodyValue.selection.start, bodyValue.selection.end).coerceIn(0, text.length)
        if (start == end) {
            val newText = text.substring(0, start) + "****" + text.substring(start)
            bodyValue = TextFieldValue(newText, TextRange(start + 2))
        } else {
            val selected = text.substring(start, end)
            val newText = text.substring(0, start) + "**" + selected + "**" + text.substring(end)
            bodyValue = TextFieldValue(newText, TextRange(start + 2 + selected.length + 2))
        }
    }

    fun toggleCheckbox(lineIndex: Int) {
        val lines = body.split('\n').toMutableList()
        val line = lines.getOrNull(lineIndex) ?: return
        val updated = when {
            line.contains("- [ ] ") -> line.replaceFirst("- [ ] ", "- [x] ")
            line.contains("- [x] ") -> line.replaceFirst("- [x] ", "- [ ] ")
            line.contains("- [X] ") -> line.replaceFirst("- [X] ", "- [ ] ")
            else -> line
        }
        if (updated != line) {
            lines[lineIndex] = updated
            val newBody = lines.joinToString("\n")
            bodyValue = TextFieldValue(newBody, TextRange(newBody.length))
            viewModel.saveNote(note.id, title, newBody, pinned, tag)
        }
    }

    fun shareNote() {
        val text = buildString {
            if (title.isNotBlank()) append(title).append("\n\n")
            append(noteSnippet(body, locale))
        }
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, title)
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(android.content.Intent.createChooser(send, null)) }
    }

    BackHandler(onBack = { closeEditor() })

    LaunchedEffect(title, body, pinned, tag) {
        delay(500)
        viewModel.saveNote(note.id, title, body, pinned, tag)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { closeEditor() }) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = stringResource(R.string.notes_back_desc)
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { shareNote() }) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.action_share)
                )
            }
            TextButton(onClick = { preview = !preview }) {
                Text(stringResource(if (preview) R.string.action_edit else R.string.action_preview))
            }
            IconButton(
                onClick = {
                    pinned = !pinned
                    viewModel.setNotePinned(note.id, pinned)
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = stringResource(
                        if (pinned) R.string.notes_unpin_desc else R.string.notes_pin_desc
                    ),
                    tint = if (pinned) MaterialTheme.colorScheme.tertiary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
            }
            IconButton(onClick = { showDeleteConfirm = true }) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (!preview) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { applyBold() }) { Text(stringResource(R.string.action_bold)) }
                TextButton(onClick = { insertAtLineStart("- ") }) { Text(stringResource(R.string.action_bullet)) }
                TextButton(onClick = { insertAtLineStart("- [ ] ") }) { Text(stringResource(R.string.action_checkbox)) }
                TextButton(onClick = { showDatePicker = true }) { Text(stringResource(R.string.action_link_day)) }
            }
        }

        if (preview) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .imePadding()
            ) {
                Text(
                    text = title.ifBlank { stringResource(R.string.notes_untitled) },
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (title.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface
                )
                if (tag.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    TagBadge(tag)
                }
                Spacer(Modifier.height(10.dp))
                if (body.isBlank()) {
                    Text(
                        text = stringResource(R.string.notes_preview_empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    NotePreview(
                        body = body,
                        locale = locale,
                        onToggleCheckbox = { index -> toggleCheckbox(index) },
                        onOpenDay = onOpenDay,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .imePadding()
            ) {
                val transparentFieldColors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                )
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.notes_title_hint),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                    },
                    textStyle = MaterialTheme.typography.headlineSmall,
                    colors = transparentFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                TextField(
                    value = bodyValue,
                    onValueChange = { bodyValue = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.notes_body_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    colors = transparentFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it },
                    label = { Text(stringResource(R.string.field_tag_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )
            }
        }
    }

    if (showDatePicker) {
        ForestDatePickerDialog(
            initialDate = rememberToday(),
            onDismiss = { showDatePicker = false },
            onPick = { date ->
                insertText("[[$date]]")
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.notes_delete_title)) },
            text = { Text(stringResource(R.string.notes_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteNote(note.id)
                        onBack()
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
private fun NotePreview(
    body: String,
    locale: Locale,
    onToggleCheckbox: (Int) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val lines = body.split('\n')
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        lines.forEachIndexed { index, rawLine ->
            val line = rawLine.trimStart()
            when {
                line.startsWith("- [ ] ") || line.startsWith("- [x] ") || line.startsWith("- [X] ") -> {
                    val checked = !line.startsWith("- [ ] ")
                    val content = line.substring(6)
                    Row(verticalAlignment = Alignment.Top) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleCheckbox(index) },
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = inlineNoteText(content, locale, linkColor, onOpenDay),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (checked) TextDecoration.LineThrough else null,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                }
                line.startsWith("- ") || line.startsWith("* ") -> {
                    Row {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(16.dp)
                        )
                        Text(
                            text = inlineNoteText(line.substring(2), locale, linkColor, onOpenDay),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                line.isBlank() -> Spacer(Modifier.height(8.dp))
                else -> Text(
                    text = inlineNoteText(rawLine, locale, linkColor, onOpenDay),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun inlineNoteText(
    text: String,
    locale: Locale,
    linkColor: Color,
    onOpenDay: (LocalDate) -> Unit
): AnnotatedString = buildAnnotatedString {
    fun appendPlain(plain: String) {
        val datePattern = Regex("""\[\[(\d{4}-\d{2}-\d{2})\]\]""")
        var cursor = 0
        datePattern.findAll(plain).forEach { match ->
            if (match.range.first > cursor) append(plain.substring(cursor, match.range.first))
            val date = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull()
            if (date != null) {
                val label = ForestDates.shortDate(date, locale, includeYear = true)
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "note-day-$date",
                        styles = TextLinkStyles(
                            style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                        )
                    ) { onOpenDay(date) }
                ) { append(label) }
            } else {
                append(match.value)
            }
            cursor = match.range.last + 1
        }
        if (cursor < plain.length) append(plain.substring(cursor))
    }

    var index = 0
    while (index < text.length) {
        val boldStart = text.indexOf("**", index)
        if (boldStart < 0) {
            appendPlain(text.substring(index))
            break
        }
        val boldEnd = text.indexOf("**", boldStart + 2)
        if (boldEnd < 0) {
            appendPlain(text.substring(index))
            break
        }
        if (boldStart > index) appendPlain(text.substring(index, boldStart))
        val inner = text.substring(boldStart + 2, boldEnd)
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(inner) }
        index = boldEnd + 2
    }
}
