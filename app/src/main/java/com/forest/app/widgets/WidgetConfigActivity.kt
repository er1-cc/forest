package com.forest.app.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.forest.app.R
import com.forest.app.data.AppSettings
import com.forest.app.data.LocaleHelper
import com.forest.app.data.SettingsRepository
import com.forest.app.ui.currentLocale
import com.forest.app.ui.theme.ForestTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WidgetConfigActivity : ComponentActivity() {

    private var widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }
        // If the user backs out or closes the screen, the launcher removes the new widget.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))

        val settingsRepository = SettingsRepository(applicationContext)
        setContent {
            val settings by settingsRepository.flow.collectAsStateWithLifecycle(initialValue = AppSettings())
            ForestTheme(
                themeMode = settings.theme,
                dynamicColor = settings.dynamicColor,
                accent = settings.accent,
                font = settings.font
            ) {
                WidgetConfigContent(
                    widgetId = widgetId,
                    isTodayWidget = AppWidgetManager.getInstance(applicationContext)
                        .getAppWidgetInfo(widgetId)?.provider?.className in setOf(
                            TodayWidgetProvider::class.java.name,
                            TodaySmallWidgetProvider::class.java.name
                        ),
                    settings = settings,
                    onCancel = { finish() },
                    onSave = { style -> saveAndFinish(style) }
                )
            }
        }
    }

    private fun saveAndFinish(style: WidgetStyle) {
        WidgetStyleStore.save(applicationContext, widgetId, style)
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                TodayWidgetProvider.updateAllWidgets(applicationContext)
                TodaySmallWidgetProvider.updateAllWidgets(applicationContext)
                WeekWidgetProvider.updateAllWidgets(applicationContext)
                MonthWidgetProvider.updateAllWidgets(applicationContext)
                MonthSmallWidgetProvider.updateAllWidgets(applicationContext)
            }
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}

@Composable
private fun WidgetConfigContent(
    widgetId: Int,
    isTodayWidget: Boolean,
    settings: AppSettings,
    onCancel: () -> Unit,
    onSave: (WidgetStyle) -> Unit
) {
    val context = LocalContext.current
    val locale = currentLocale()
    val systemDark = isSystemInDarkTheme()
    val initialStyle = remember(widgetId) { WidgetStyleStore.get(context, widgetId) }
    var background by remember { mutableStateOf(initialStyle.background) }
    var tone by remember { mutableStateOf(initialStyle.tone) }
    var todayShow by remember { mutableStateOf(initialStyle.todayShow) }
    var monthTap by remember { mutableStateOf(initialStyle.monthTap) }
    val style = WidgetStyle(background, tone, todayShow, monthTap)
    val palette = remember(background, tone, systemDark, settings.dynamicColor, settings.accent) {
        WidgetSupport.palette(context.applicationContext, style, systemDark, settings.dynamicColor, settings.accent)
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.widget_config_title),
                style = MaterialTheme.typography.headlineMedium
            )

            WidgetPreview(
                semiTransparent = background == WidgetStyle.BACKGROUND_SEMI,
                palette = palette,
                darkPreview = when (tone) {
                    WidgetStyle.TONE_LIGHT -> true
                    WidgetStyle.TONE_DARK -> false
                    else -> systemDark
                }
            )

            Text(
                text = stringResource(R.string.widget_config_background),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
            ChoiceGroup(
                options = listOf(
                    WidgetStyle.BACKGROUND_SEMI to R.string.widget_config_bg_semi,
                    WidgetStyle.BACKGROUND_CLEAR to R.string.widget_config_bg_clear
                ),
                selected = background,
                onSelect = { background = it }
            )

            Text(
                text = stringResource(R.string.widget_config_tone),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
            )
            ChoiceGroup(
                options = listOf(
                    WidgetStyle.TONE_AUTO to R.string.widget_config_tone_auto,
                    WidgetStyle.TONE_LIGHT to R.string.widget_config_tone_light,
                    WidgetStyle.TONE_DARK to R.string.widget_config_tone_dark
                ),
                selected = tone,
                onSelect = { tone = it }
            )

            if (isTodayWidget) {
                Text(
                    text = stringResource(R.string.widget_config_today_show),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
                ChoiceGroup(
                    options = listOf(
                        WidgetStyle.SHOW_ALL to R.string.widget_config_show_all,
                        WidgetStyle.SHOW_EVENTS to R.string.widget_config_show_events,
                        WidgetStyle.SHOW_TASKS to R.string.widget_config_show_tasks
                    ),
                    selected = todayShow,
                    onSelect = { todayShow = it }
                )
            } else {
                Text(
                    text = stringResource(R.string.widget_config_month_tap),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                )
                ChoiceGroup(
                    options = listOf(
                        WidgetStyle.TAP_TODAY to R.string.widget_config_tap_today,
                        WidgetStyle.TAP_AGENDA to R.string.widget_config_tap_agenda
                    ),
                    selected = monthTap,
                    onSelect = { monthTap = it }
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.action_cancel)) }
                Button(
                    onClick = { onSave(WidgetStyle(background, tone, todayShow, monthTap)) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.action_save)) }
            }
        }
    }
}

@Composable
private fun ChoiceGroup(
    options: List<Pair<String, Int>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            options.forEach { (value, labelRes) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = selected == value,
                            role = Role.RadioButton,
                            onClick = { onSelect(value) }
                        )
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected == value, onClick = null)
                    Spacer(Modifier.width(8.dp))
                    Text(text = stringResource(labelRes), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun WidgetPreview(
    semiTransparent: Boolean,
    palette: WidgetPalette,
    darkPreview: Boolean
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .height(184.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        if (darkPreview) {
                            listOf(Color(0xFF18202B), Color(0xFF2A3648), Color(0xFF111821))
                        } else {
                            listOf(Color(0xFFDDE7F5), Color(0xFFF2E7F3), Color(0xFFE4ECF7))
                        }
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (semiTransparent) {
                            Modifier.background(Color(palette.panel))
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = stringResource(R.string.widget_config_preview_date),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(palette.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.widget_config_preview_next),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(palette.muted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(14.dp))
                PreviewRow(dot = palette.holiday, text = stringResource(R.string.widget_config_preview_line1), palette = palette)
                Spacer(Modifier.height(8.dp))
                PreviewRow(dot = palette.event, text = stringResource(R.string.widget_config_preview_line2), palette = palette)
            }
        }
    }
}

@Composable
private fun PreviewRow(dot: Int, text: String, palette: WidgetPalette) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(Color(dot))
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(palette.text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
