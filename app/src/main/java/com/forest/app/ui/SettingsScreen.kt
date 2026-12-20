package com.forest.app.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.forest.app.BuildConfig
import com.forest.app.MainViewModel
import com.forest.app.PcSyncState
import com.forest.app.R
import com.forest.app.data.AppLock
import com.forest.app.data.AppSettings
import com.forest.app.data.LocaleHelper
import com.forest.app.data.PcSync
import com.forest.app.domain.PcSyncProtocol
import com.forest.app.domain.ReminderRules
import com.forest.app.reminders.NotificationHelper
import com.forest.app.reminders.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

internal tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    settings: AppSettings,
    onLanguageSelected: (String) -> Unit,
    onDataRestored: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var notificationsAllowed by remember { mutableStateOf(NotificationHelper.canPostNotifications(context)) }
    var exactAllowed by remember { mutableStateOf(ReminderScheduler.canScheduleExact(context)) }
    var showDefaultSheet by remember { mutableStateOf(false) }
    var pendingImportText by remember { mutableStateOf<String?>(null) }
    var showImportConfirm by remember { mutableStateOf(false) }
    var lockEnabled by remember { mutableStateOf(AppLock.isEnabled(context)) }
    var pinDialogMode by remember { mutableStateOf<String?>(null) }
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val pcConfig = remember { PcSync.config(context) }
    var pcAddress by remember { mutableStateOf(pcConfig.address) }
    var pcCode by remember { mutableStateOf(pcConfig.code) }
    var pcAutoSync by remember { mutableStateOf(pcConfig.autoSync) }
    var pcLastSync by remember { mutableStateOf(pcConfig.lastSyncAt) }
    val pcSyncState by viewModel.pcSyncState.collectAsState()

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup { text ->
                if (text == null) {
                    Toast.makeText(context, R.string.backup_error_export, Toast.LENGTH_SHORT).show()
                } else {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver.openOutputStream(uri)?.use { out ->
                                    out.write(text.toByteArray(Charsets.UTF_8))
                                } ?: error("no stream")
                            }.isSuccess
                        }
                        Toast.makeText(
                            context,
                            if (ok) R.string.backup_success_export else R.string.backup_error_export,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    val icsExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/calendar")
    ) { uri ->
        if (uri != null) {
            viewModel.exportIcs { text ->
                if (text == null) {
                    Toast.makeText(context, R.string.ics_error_export, Toast.LENGTH_SHORT).show()
                } else {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver.openOutputStream(uri)?.use { out ->
                                    out.write(text.toByteArray(Charsets.UTF_8))
                                } ?: error("no stream")
                            }.isSuccess
                        }
                        Toast.makeText(
                            context,
                            if (ok) R.string.ics_success_export else R.string.ics_error_export,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    val icsImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (text == null) {
                    Toast.makeText(context, R.string.ics_error_import, Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.importIcs(text) { count ->
                        val message = when {
                            count < 0 -> R.string.ics_error_import
                            count == 0 -> R.string.ics_no_events
                            else -> null
                        }
                        if (message != null) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                        else Toast.makeText(context, context.getString(R.string.ics_success_import, count), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }.getOrNull()
                }
                if (text == null) {
                    Toast.makeText(context, R.string.backup_error_import, Toast.LENGTH_SHORT).show()
                } else {
                    pendingImportText = text
                    showImportConfirm = true
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsAllowed = NotificationHelper.canPostNotifications(context)
                exactAllowed = ReminderScheduler.canScheduleExact(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        notificationsAllowed = NotificationHelper.canPostNotifications(context)
    }

    fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        if (runCatching { context.startActivity(intent) }.isFailure) openAppDetails(context)
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            if (runCatching { context.startActivity(intent) }.isFailure) openAppDetails(context)
        }
    }

    val defaultSummary = leadSummary(settings.defaultOffsets, allDay = true, atStartLabelRes = R.string.reminder_on_day)
    val defaultTimeText = ReminderRules.formatTime(ReminderRules.parseTime(settings.defaultTime))

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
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
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineLarge
                )
            }
        }

        // Language
        item {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                SectionTitle(stringResource(R.string.settings_language))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        val languages = listOf(
                            LocaleHelper.SYSTEM to R.string.settings_language_system,
                            LocaleHelper.ENGLISH to R.string.settings_language_english,
                            LocaleHelper.LITHUANIAN to R.string.settings_language_lithuanian
                        )
                        languages.forEach { (tag, labelRes) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = settings.language == tag,
                                        role = Role.RadioButton,
                                        onClick = { onLanguageSelected(tag) }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = settings.language == tag, onClick = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            }
        }

        // Appearance
        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle(stringResource(R.string.settings_appearance))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.settings_theme),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val themes = listOf(
                                AppSettings.THEME_SYSTEM to R.string.settings_theme_system,
                                AppSettings.THEME_LIGHT to R.string.settings_theme_light,
                                AppSettings.THEME_DARK to R.string.settings_theme_dark
                            )
                            themes.forEach { (mode, labelRes) ->
                                FilterChip(
                                    selected = settings.theme == mode,
                                    onClick = { viewModel.setTheme(mode) },
                                    label = { Text(stringResource(labelRes)) },
                                    leadingIcon = if (settings.theme == mode) {
                                        {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        val accentEnabled = !(supportsDynamic && settings.dynamicColor)
                        Text(
                            text = stringResource(R.string.settings_accent),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        val accentDot: (String) -> Color = { key ->
                            when (key) {
                                AppSettings.ACCENT_OCEAN -> Color(0xFF1F5F9E)
                                AppSettings.ACCENT_SUNSET -> Color(0xFFA8551A)
                                AppSettings.ACCENT_BERRY -> Color(0xFFA23B6B)
                                else -> Color(0xFF1F7A4A)
                            }
                        }
                        val accentRows = listOf(
                            listOf(
                                AppSettings.ACCENT_FOREST to R.string.accent_forest,
                                AppSettings.ACCENT_OCEAN to R.string.accent_ocean
                            ),
                            listOf(
                                AppSettings.ACCENT_SUNSET to R.string.accent_sunset,
                                AppSettings.ACCENT_BERRY to R.string.accent_berry
                            )
                        )
                        accentRows.forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { (key, labelRes) ->
                                    val selected = accentEnabled && settings.accent == key
                                    FilterChip(
                                        selected = selected,
                                        enabled = accentEnabled,
                                        onClick = { viewModel.setAccent(key) },
                                        label = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(CircleShape)
                                                        .background(accentDot(key))
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(labelRes))
                                            }
                                        },
                                        leadingIcon = if (selected) {
                                            {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else null
                                    )
                                }
                            }
                        }
                        if (!accentEnabled) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.settings_accent_wallpaper_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.settings_font),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val fonts = listOf(
                                AppSettings.FONT_DEFAULT to R.string.font_default,
                                AppSettings.FONT_ROUNDED to R.string.font_rounded,
                                AppSettings.FONT_SERIF to R.string.font_serif
                            )
                            fonts.forEach { (key, labelRes) ->
                                FilterChip(
                                    selected = settings.font == key,
                                    onClick = { viewModel.setFont(key) },
                                    label = { Text(stringResource(labelRes)) },
                                    leadingIcon = if (settings.font == key) {
                                        {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.settings_week_start),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val weekStarts = listOf(
                                AppSettings.WEEK_START_MONDAY to R.string.week_start_monday,
                                AppSettings.WEEK_START_SUNDAY to R.string.week_start_sunday
                            )
                            weekStarts.forEach { (key, labelRes) ->
                                FilterChip(
                                    selected = settings.weekStart == key,
                                    onClick = { viewModel.setWeekStart(key) },
                                    label = { Text(stringResource(labelRes)) },
                                    leadingIcon = if (settings.weekStart == key) {
                                        {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_wallpaper_colours),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = stringResource(
                                        if (supportsDynamic) R.string.settings_wallpaper_desc
                                        else R.string.settings_wallpaper_unavailable
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = supportsDynamic && settings.dynamicColor,
                                onCheckedChange = { viewModel.setDynamicColor(it) },
                                enabled = supportsDynamic
                            )
                        }
                    }
                }
            }
        }

        // Default reminders
        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle(stringResource(R.string.settings_reminders))
                Surface(
                    onClick = { showDefaultSheet = true },
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_lead_times),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "$defaultSummary · $defaultTimeText",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_reminders_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp)
                )
            }
        }

        // Notifications
        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle(stringResource(R.string.settings_notifications))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = if (notificationsAllowed) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_notifications_status),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(
                                        if (notificationsAllowed) R.string.settings_notifications_allowed
                                        else R.string.settings_notifications_off
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (notificationsAllowed) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = stringResource(
                                        if (notificationsAllowed) R.string.settings_notifications_allowed_desc
                                        else R.string.settings_notifications_off_desc
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!notificationsAllowed) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        openNotificationSettings()
                                    }
                                },
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(stringResource(R.string.settings_allow_notifications))
                            }
                            TextButton(onClick = { openNotificationSettings() }) {
                                Text(stringResource(R.string.action_open_settings))
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(Modifier.height(12.dp))

                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = if (exactAllowed) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_exact_status),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(
                                        if (exactAllowed) R.string.settings_exact_on else R.string.settings_exact_off
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (exactAllowed) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = stringResource(
                                        if (exactAllowed) R.string.settings_exact_on_desc
                                        else R.string.settings_exact_off_desc
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!exactAllowed) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { openExactAlarmSettings() },
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(stringResource(R.string.settings_exact_button))
                            }
                        }
                    }
                }
            }
        }

        // Backup
        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle(stringResource(R.string.settings_backup))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_backup_text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { exportLauncher.launch("forest-backup-${LocalDate.now()}.json") },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.settings_backup_export))
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.settings_backup_import))
                        }
                    }
                }
            }
        }

        // Sync to PC
        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle(stringResource(R.string.settings_pc_sync))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_pc_sync_text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = pcAddress,
                            onValueChange = { pcAddress = it },
                            label = { Text(stringResource(R.string.settings_pc_address)) },
                            placeholder = { Text(stringResource(R.string.settings_pc_address_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pcCode,
                            onValueChange = { pcCode = PcSyncProtocol.cleanCode(it) },
                            label = { Text(stringResource(R.string.settings_pc_code)) },
                            placeholder = { Text(stringResource(R.string.settings_pc_code_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_pc_auto),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(R.string.settings_pc_auto_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = pcAutoSync,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        val address = PcSyncProtocol.normalizeAddress(pcAddress)
                                        val code = PcSyncProtocol.cleanCode(pcCode)
                                        if (address.isEmpty()) {
                                            Toast.makeText(context, R.string.pc_error_address, Toast.LENGTH_SHORT).show()
                                        } else if (code.length != 6) {
                                            Toast.makeText(context, R.string.pc_error_code, Toast.LENGTH_SHORT).show()
                                        } else {
                                            pcAddress = address
                                            pcCode = code
                                            PcSync.saveConfig(context, address, code)
                                            pcAutoSync = true
                                            viewModel.setPcAutoSync(true)
                                        }
                                    } else {
                                        pcAutoSync = false
                                        viewModel.setPcAutoSync(false)
                                    }
                                }
                            )
                        }
                        Button(
                            onClick = {
                                viewModel.syncToPc(pcAddress, pcCode) { state ->
                                    when (state) {
                                        is PcSyncState.Done -> {
                                            pcLastSync = state.syncedAt
                                            pcAddress = PcSync.config(context).address
                                            pcCode = PcSync.config(context).code
                                            Toast.makeText(context, R.string.pc_success, Toast.LENGTH_SHORT).show()
                                        }
                                        is PcSyncState.Error -> Toast.makeText(
                                            context,
                                            context.getString(pcSyncErrorRes(state.reason)),
                                            Toast.LENGTH_LONG
                                        ).show()
                                        else -> Unit
                                    }
                                }
                            },
                            enabled = pcSyncState != PcSyncState.Syncing,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (pcSyncState == PcSyncState.Syncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                stringResource(
                                    if (pcSyncState == PcSyncState.Syncing) R.string.settings_pc_syncing
                                    else R.string.settings_pc_sync_now
                                )
                            )
                        }
                        val statusText: String = when (val state = pcSyncState) {
                            is PcSyncState.Syncing -> stringResource(R.string.settings_pc_syncing)
                            is PcSyncState.Error -> stringResource(pcSyncErrorRes(state.reason))
                            is PcSyncState.Done -> stringResource(R.string.settings_pc_last_sync, formatPcSyncTime(state.syncedAt))
                            else -> if (pcLastSync > 0) {
                                stringResource(R.string.settings_pc_last_sync, formatPcSyncTime(pcLastSync))
                            } else {
                                stringResource(R.string.settings_pc_never)
                            }
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (pcSyncState is PcSyncState.Error) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Calendar files (.ics)
        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle(stringResource(R.string.settings_ics))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_ics_text),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { icsExportLauncher.launch("forest-calendar-${LocalDate.now()}.ics") },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.settings_ics_export))
                        }
                        OutlinedButton(
                            onClick = { icsImportLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.settings_ics_import))
                        }
                    }
                }
            }
        }

        // Security
        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle(stringResource(R.string.settings_security))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_app_lock),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(R.string.settings_app_lock_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = lockEnabled,
                                onCheckedChange = { checked ->
                                    pinDialogMode = if (checked) "enable" else "disable"
                                }
                            )
                        }
                        if (lockEnabled) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { pinDialogMode = "change" },
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(stringResource(R.string.settings_change_pin))
                            }
                        }
                    }
                }
            }
        }

        // Holiday sources
        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle(stringResource(R.string.settings_sources))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.settings_sources_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        // Widgets
        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle(stringResource(R.string.settings_widgets))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.settings_widgets_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline
                )
                TextButton(onClick = { viewModel.checkForUpdate(silent = false) }) {
                    Text(stringResource(R.string.settings_check_updates))
                }
            }
        }
    }

    if (showDefaultSheet) {
        DefaultRemindersSheet(
            currentOffsets = settings.defaultOffsets,
            currentTime = settings.defaultTime,
            onDismiss = { showDefaultSheet = false },
            onSave = { offsets, time -> viewModel.setDefaultReminders(offsets, time) }
        )
    }

    val activePinMode = pinDialogMode
    if (activePinMode != null) {
        AppLockPinDialog(
            mode = activePinMode,
            onDismiss = { pinDialogMode = null },
            onDone = { enabled -> lockEnabled = enabled }
        )
    }

    val pendingText = pendingImportText
    if (showImportConfirm && pendingText != null) {
        AlertDialog(
            onDismissRequest = {
                showImportConfirm = false
                pendingImportText = null
            },
            title = { Text(stringResource(R.string.backup_confirm_title)) },
            text = { Text(stringResource(R.string.backup_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showImportConfirm = false
                    pendingImportText = null
                    viewModel.importBackup(pendingText) { ok ->
                        if (ok) {
                            Toast.makeText(context, R.string.backup_success_import, Toast.LENGTH_SHORT).show()
                            onDataRestored()
                        } else {
                            Toast.makeText(context, R.string.backup_error_import, Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text(stringResource(R.string.action_restore)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showImportConfirm = false
                    pendingImportText = null
                }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

private fun pcSyncErrorRes(reason: String): Int = when (reason) {
    "address" -> R.string.pc_error_address
    "code" -> R.string.pc_error_code
    "bad_code" -> R.string.pc_error_bad_code
    "too_large" -> R.string.pc_error_too_large
    "unreachable" -> R.string.pc_error_unreachable
    else -> R.string.pc_error_server
}

private fun formatPcSyncTime(at: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))

@Composable
private fun PinField(labelRes: Int, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(labelRes)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AppLockPinDialog(
    mode: String,
    onDismiss: () -> Unit,
    onDone: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var current by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    val needsCurrent = mode != "enable"
    val needsNew = mode != "disable"
    val titleRes = when (mode) {
        "enable" -> R.string.lock_enable_title
        "change" -> R.string.lock_change_title
        else -> R.string.lock_disable_title
    }
    fun digits(value: String): String = value.filter { it.isDigit() }.take(AppLock.LENGTH)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (needsCurrent) {
                    PinField(R.string.lock_current_pin, current) {
                        current = digits(it)
                        errorRes = null
                    }
                }
                if (needsNew) {
                    PinField(R.string.lock_new_pin, newPin) {
                        newPin = digits(it)
                        errorRes = null
                    }
                    PinField(R.string.lock_confirm_pin, confirm) {
                        confirm = digits(it)
                        errorRes = null
                    }
                }
                val error = errorRes
                if (error != null) {
                    Text(
                        text = stringResource(error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (needsCurrent && !AppLock.check(context, current)) {
                    errorRes = R.string.lock_error_wrong
                    return@TextButton
                }
                if (needsNew) {
                    if (!AppLock.isValidPin(newPin)) {
                        errorRes = R.string.lock_error_length
                        return@TextButton
                    }
                    if (newPin != confirm) {
                        errorRes = R.string.lock_error_confirm
                        return@TextButton
                    }
                    AppLock.setPin(context, newPin)
                    Toast.makeText(context, R.string.lock_pin_saved, Toast.LENGTH_SHORT).show()
                    onDone(true)
                } else {
                    AppLock.disable(context)
                    Toast.makeText(context, R.string.lock_pin_disabled, Toast.LENGTH_SHORT).show()
                    onDone(false)
                }
                onDismiss()
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

private fun openAppDetails(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
    }
    runCatching { context.startActivity(intent) }
}
