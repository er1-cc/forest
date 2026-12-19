package com.forest.app.ui

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.forest.app.MainViewModel
import com.forest.app.R
import com.forest.app.data.LocaleHelper
import com.forest.app.domain.DeepLinks
import com.forest.app.domain.ForestDeepLink
import com.forest.app.reminders.NotificationHelper
import kotlinx.coroutines.launch
import java.time.LocalDate

data class CalendarRequest(
    val id: Long,
    val date: String? = null,
    val eventId: Long? = null,
    val holidayId: String? = null,
    val holidayDate: String? = null,
    val agenda: Boolean = false,
    val week: Boolean = false,
    val openNew: Boolean = false
)

private enum class ForestTab(val labelRes: Int, val iconRes: Int) {
    Calendar(R.string.nav_calendar, R.drawable.ic_calendar),
    Reminders(R.string.nav_reminders, R.drawable.ic_reminder),
    Notes(R.string.nav_notes, R.drawable.ic_note),
    Settings(R.string.nav_settings, R.drawable.ic_settings)
}

@Composable
fun ForestRoot(
    viewModel: MainViewModel,
    deepLink: ForestDeepLink?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val activity = context.findActivity()

    val events by viewModel.events.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val holidayPrefs by viewModel.holidayPrefs.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val undoState by viewModel.undo.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val undoLabel = stringResource(R.string.action_undo)

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var calendarRequest by remember { mutableStateOf<CalendarRequest?>(null) }
    var taskRequestId by remember { mutableStateOf<Long?>(null) }
    var newTaskNonce by remember { mutableStateOf<Long?>(null) }
    var noteRequestId by remember { mutableStateOf<Long?>(null) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val openMenu: () -> Unit = { scope.launch { drawerState.open() } }

    LaunchedEffect(undoState?.id) {
        val item = undoState ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = context.getString(item.messageRes),
            actionLabel = undoLabel,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.performUndo(item.id)
        else viewModel.dismissUndo(item.id)
    }

    LaunchedEffect(deepLink, events, tasks) {
        val link = deepLink ?: return@LaunchedEffect
        if (events == null || tasks == null) return@LaunchedEffect
        val allEvents = events.orEmpty()
        val allTasks = tasks.orEmpty()
        showSearch = false
        when (link.dest) {
            DeepLinks.EVENT -> {
                val event = link.id?.let { id -> allEvents.firstOrNull { it.id == id } }
                selectedTab = ForestTab.Calendar.ordinal
                calendarRequest = CalendarRequest(
                    id = System.nanoTime(),
                    date = event?.startDate ?: link.date,
                    eventId = event?.id
                )
            }
            DeepLinks.HOLIDAY -> {
                selectedTab = ForestTab.Calendar.ordinal
                calendarRequest = CalendarRequest(
                    id = System.nanoTime(),
                    date = link.date,
                    holidayId = link.holidayId,
                    holidayDate = link.date
                )
            }
            DeepLinks.TASK -> {
                val task = link.id?.let { id -> allTasks.firstOrNull { it.id == id } }
                selectedTab = ForestTab.Reminders.ordinal
                taskRequestId = task?.id
            }
            DeepLinks.DAY -> {
                selectedTab = ForestTab.Calendar.ordinal
                calendarRequest = CalendarRequest(id = System.nanoTime(), date = link.date)
            }
            DeepLinks.AGENDA -> {
                selectedTab = ForestTab.Calendar.ordinal
                calendarRequest = CalendarRequest(id = System.nanoTime(), agenda = true)
            }
            DeepLinks.NEW_EVENT -> {
                selectedTab = ForestTab.Calendar.ordinal
                calendarRequest = CalendarRequest(
                    id = System.nanoTime(),
                    date = LocalDate.now().toString(),
                    openNew = true
                )
            }
            DeepLinks.NEW_TASK -> {
                selectedTab = ForestTab.Reminders.ordinal
                newTaskNonce = System.nanoTime()
            }
            DeepLinks.NEW_NOTE -> {
                selectedTab = ForestTab.Notes.ordinal
                viewModel.createNote { id -> noteRequestId = id }
            }
            else -> selectedTab = ForestTab.Calendar.ordinal
        }
        onDeepLinkConsumed()
    }

    // First-run notification prompt. It appears once; Settings always shows the current status.
    val uiPrefs = remember { context.applicationContext.getSharedPreferences("forest_ui", Context.MODE_PRIVATE) }
    var showNotificationDialog by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        viewModel.checkForUpdate(silent = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.canPostNotifications(context) &&
            !uiPrefs.getBoolean("notif_asked", false)
        ) {
            showNotificationDialog = true
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            BackHandler(enabled = drawerState.isOpen && !showSearch) { scope.launch { drawerState.close() } }
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = true,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Column(modifier = Modifier.padding(top = 16.dp)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = 28.dp, end = 24.dp, top = 16.dp, bottom = 16.dp)
                            )
                            ForestTab.entries.forEachIndexed { index, item ->
                                NavigationDrawerItem(
                                    label = { Text(stringResource(item.labelRes)) },
                                    selected = selectedTab == index,
                                    onClick = {
                                        selectedTab = index
                                        if (item == ForestTab.Calendar) {
                                            calendarRequest = CalendarRequest(id = System.nanoTime())
                                        }
                                        scope.launch { drawerState.close() }
                                    },
                                    icon = {
                                        Icon(
                                            painter = painterResource(item.iconRes),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                )
                                if (item == ForestTab.Calendar) {
                                    NavigationDrawerItem(
                                        label = { Text(stringResource(R.string.calendar_view_week)) },
                                        selected = false,
                                        onClick = {
                                            selectedTab = ForestTab.Calendar.ordinal
                                            calendarRequest = CalendarRequest(
                                                id = System.nanoTime(),
                                                week = true
                                            )
                                            scope.launch { drawerState.close() }
                                        },
                                        icon = {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_calendar),
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                    )
                                    NavigationDrawerItem(
                                        label = { Text(stringResource(R.string.calendar_view_agenda)) },
                                        selected = false,
                                        onClick = {
                                            selectedTab = ForestTab.Calendar.ordinal
                                            calendarRequest = CalendarRequest(
                                                id = System.nanoTime(),
                                                agenda = true
                                            )
                                            scope.launch { drawerState.close() }
                                        },
                                        icon = {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_reminder),
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            ) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0)
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        AnimatedTabContent(
                            selectedIndex = selectedTab,
                            modifier = Modifier.fillMaxSize()
                        ) { index ->
                            when (ForestTab.entries[index]) {
                                ForestTab.Calendar -> CalendarScreen(
                                    viewModel = viewModel,
                                    events = events.orEmpty(),
                                    tasks = tasks.orEmpty(),
                                    holidayPrefs = holidayPrefs,
                                    settings = settings,
                                    request = calendarRequest,
                                    onRequestConsumed = { calendarRequest = null },
                                    onOpenSearch = { showSearch = true },
                                    onOpenMenu = openMenu,
                                    modifier = Modifier.fillMaxSize()
                                )

                                ForestTab.Reminders -> RemindersScreen(
                                    viewModel = viewModel,
                                    tasks = tasks.orEmpty(),
                                    settings = settings,
                                    requestTaskId = taskRequestId,
                                    newTaskNonce = newTaskNonce,
                                    onRequestConsumed = {
                                        taskRequestId = null
                                        newTaskNonce = null
                                    },
                                    onOpenSearch = { showSearch = true },
                                    onOpenMenu = openMenu,
                                    modifier = Modifier.fillMaxSize()
                                )

                                ForestTab.Notes -> NotesScreen(
                                    viewModel = viewModel,
                                    notes = notes,
                                    requestNoteId = noteRequestId,
                                    onRequestConsumed = { noteRequestId = null },
                                    onOpenDay = { date ->
                                        selectedTab = ForestTab.Calendar.ordinal
                                        calendarRequest = CalendarRequest(
                                            id = System.nanoTime(),
                                            date = date.toString()
                                        )
                                    },
                                    onOpenSearch = { showSearch = true },
                                    onOpenMenu = openMenu,
                                    modifier = Modifier.fillMaxSize()
                                )

                                ForestTab.Settings -> SettingsScreen(
                                    viewModel = viewModel,
                                    settings = settings,
                                    onLanguageSelected = { tag ->
                                        if (tag != settings.language) {
                                            LocaleHelper.setLanguage(context.applicationContext, tag)
                                            viewModel.persistLanguage(tag)
                                            activity?.recreate()
                                        }
                                    },
                                    onDataRestored = { activity?.recreate() },
                                    onOpenMenu = openMenu,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
            )

            AnimatedOverlay(
                visible = showSearch,
                modifier = Modifier.fillMaxSize()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { } },
                    color = MaterialTheme.colorScheme.background
                ) {
                    SearchScreen(
                        events = events.orEmpty(),
                        tasks = tasks.orEmpty(),
                        notes = notes,
                        onClose = { showSearch = false },
                        onOpenEvent = { id ->
                            showSearch = false
                            val event = events.orEmpty().firstOrNull { it.id == id }
                            selectedTab = ForestTab.Calendar.ordinal
                            calendarRequest = CalendarRequest(
                                id = System.nanoTime(),
                                date = event?.startDate,
                                eventId = id
                            )
                        },
                        onOpenTask = { id ->
                            showSearch = false
                            selectedTab = ForestTab.Reminders.ordinal
                            taskRequestId = id
                        },
                        onOpenNote = { id ->
                            showSearch = false
                            selectedTab = ForestTab.Notes.ordinal
                            noteRequestId = id
                        },
                        onOpenHoliday = { holidayId, date ->
                            showSearch = false
                            selectedTab = ForestTab.Calendar.ordinal
                            calendarRequest = CalendarRequest(
                                id = System.nanoTime(),
                                date = date,
                                holidayId = holidayId,
                                holidayDate = date
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    UpdateDialog(
        state = updateState,
        onDismiss = { viewModel.dismissUpdate() },
        onUpdate = { info -> viewModel.downloadUpdate(info) },
        onInstall = { viewModel.installUpdate() },
        onSkipVersion = { version -> viewModel.skipUpdate(version) }
    )

    if (showNotificationDialog) {
        AlertDialog(
            onDismissRequest = {
                uiPrefs.edit().putBoolean("notif_asked", true).apply()
                showNotificationDialog = false
            },
            title = { Text(stringResource(R.string.notifications_dialog_title)) },
            text = { Text(stringResource(R.string.notifications_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        uiPrefs.edit().putBoolean("notif_asked", true).apply()
                        showNotificationDialog = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                ) { Text(stringResource(R.string.action_allow)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        uiPrefs.edit().putBoolean("notif_asked", true).apply()
                        showNotificationDialog = false
                    }
                ) { Text(stringResource(R.string.action_not_now)) }
            }
        )
    }
}
