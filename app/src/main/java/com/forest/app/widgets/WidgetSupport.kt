package com.forest.app.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.core.graphics.ColorUtils
import com.forest.app.MainActivity
import com.forest.app.R
import com.forest.app.data.AppSettings
import com.forest.app.data.EventEntity
import com.forest.app.data.ForestDatabase
import com.forest.app.data.LocaleHelper
import com.forest.app.data.SettingsRepository
import com.forest.app.data.TaskEntity
import com.forest.app.domain.DeepLinks
import com.forest.app.domain.ForestDates
import com.forest.app.domain.ForestDeepLink
import com.forest.app.domain.HolidayKind
import com.forest.app.domain.HolidayOccurrence
import com.forest.app.domain.Holidays
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.RepeatRules
import com.forest.app.ui.theme.ForestAccents
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale

data class WidgetStyle(
    val background: String = BACKGROUND_SEMI,
    val tone: String = TONE_AUTO,
    val todayShow: String = SHOW_ALL,
    val monthTap: String = TAP_TODAY
) {
    companion object {
        const val BACKGROUND_SEMI = "semi"
        const val BACKGROUND_CLEAR = "clear"
        const val TONE_AUTO = "auto"
        const val TONE_LIGHT = "light"
        const val TONE_DARK = "dark"
        const val SHOW_ALL = "all"
        const val SHOW_EVENTS = "events"
        const val SHOW_TASKS = "tasks"
        const val TAP_TODAY = "today"
        const val TAP_AGENDA = "agenda"
    }
}

object WidgetStyleStore {
    private const val PREFS = "forest_widgets"

    fun get(context: Context, widgetId: Int): WidgetStyle {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val background = prefs.getString("bg_$widgetId", WidgetStyle.BACKGROUND_SEMI)
            ?.takeIf { it == WidgetStyle.BACKGROUND_SEMI || it == WidgetStyle.BACKGROUND_CLEAR }
            ?: WidgetStyle.BACKGROUND_SEMI
        val tone = prefs.getString("tone_$widgetId", WidgetStyle.TONE_AUTO)
            ?.takeIf { it == WidgetStyle.TONE_AUTO || it == WidgetStyle.TONE_LIGHT || it == WidgetStyle.TONE_DARK }
            ?: WidgetStyle.TONE_AUTO
        val todayShow = prefs.getString("show_$widgetId", WidgetStyle.SHOW_ALL)
            ?.takeIf { it == WidgetStyle.SHOW_ALL || it == WidgetStyle.SHOW_EVENTS || it == WidgetStyle.SHOW_TASKS }
            ?: WidgetStyle.SHOW_ALL
        val monthTap = prefs.getString("tap_$widgetId", WidgetStyle.TAP_TODAY)
            ?.takeIf { it == WidgetStyle.TAP_TODAY || it == WidgetStyle.TAP_AGENDA }
            ?: WidgetStyle.TAP_TODAY
        return WidgetStyle(background, tone, todayShow, monthTap)
    }

    fun save(context: Context, widgetId: Int, style: WidgetStyle) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("bg_$widgetId", style.background)
            .putString("tone_$widgetId", style.tone)
            .putString("show_$widgetId", style.todayShow)
            .putString("tap_$widgetId", style.monthTap)
            .apply()
    }

    fun remove(context: Context, widgetId: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("bg_$widgetId")
            .remove("tone_$widgetId")
            .remove("show_$widgetId")
            .remove("tap_$widgetId")
            .apply()
    }
}

/** Colours resolved from the wallpaper palette on Android 12+, with a Forest fallback. */
data class WidgetPalette(
    val panel: Int,
    val text: Int,
    val muted: Int,
    val event: Int,
    val holiday: Int,
    val task: Int,
    val todayBackground: Int,
    val todayText: Int
)

data class WidgetData(
    val events: List<EventEntity>,
    val tasks: List<TaskEntity>,
    val settings: AppSettings,
    val today: LocalDate
)

data class WidgetDayMarker(
    val holiday: Boolean = false,
    val event: Boolean = false,
    val task: Boolean = false
) {
    val hasAny: Boolean get() = holiday || event || task
}

object WidgetSupport {

    suspend fun loadData(context: Context): WidgetData {
        val appContext = context.applicationContext
        val db = ForestDatabase.get(appContext)
        val settings = SettingsRepository(appContext).get()
        return WidgetData(
            events = db.eventDao().getAll(),
            tasks = db.taskDao().getAll(),
            settings = settings,
            today = LocalDate.now()
        )
    }

    fun isSystemDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun palette(
        context: Context,
        style: WidgetStyle,
        systemDark: Boolean,
        dynamicColor: Boolean,
        accent: String = AppSettings.ACCENT_FOREST
    ): WidgetPalette {
        // Light tone means light text and icons, for use over dark wallpapers.
        val dark = when (style.tone) {
            WidgetStyle.TONE_LIGHT -> true
            WidgetStyle.TONE_DARK -> false
            else -> systemDark
        }
        val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        if (!useDynamic) {
            val accentSpec = ForestAccents.get(accent)
            return if (dark) {
                WidgetPalette(
                    panel = ColorUtils.setAlphaComponent(Color.parseColor("#1A211C"), 112),
                    text = Color.parseColor("#E7EDE4"),
                    muted = Color.parseColor("#AEB8AC"),
                    event = accentSpec.widgetEventDark,
                    holiday = Color.parseColor("#E5B68F"),
                    task = Color.parseColor("#A9C3F0"),
                    todayBackground = ColorUtils.setAlphaComponent(accentSpec.widgetEventDark, 70),
                    todayText = accentSpec.widgetTodayTextDark
                )
            } else {
                WidgetPalette(
                    panel = ColorUtils.setAlphaComponent(Color.parseColor("#FBF8F1"), 150),
                    text = Color.parseColor("#1B211A"),
                    muted = Color.parseColor("#5B665B"),
                    event = accentSpec.widgetEventLight,
                    holiday = Color.parseColor("#8A5A36"),
                    task = Color.parseColor("#3F5F8A"),
                    todayBackground = ColorUtils.setAlphaComponent(accentSpec.widgetEventLight, 56),
                    todayText = accentSpec.widgetTodayTextLight
                )
            }
        }

        // Android system palette tones run from 0 (lightest) to 1000 (darkest).
        return if (dark) {
            val panelBase = sysColor(context, android.R.color.system_neutral1_900, Color.parseColor("#1A211C"))
            val accent1 = sysColor(context, android.R.color.system_accent1_300, Color.parseColor("#8FD5AF"))
            WidgetPalette(
                panel = ColorUtils.setAlphaComponent(panelBase, 112),
                text = sysColor(context, android.R.color.system_neutral1_100, Color.parseColor("#E7EDE4")),
                muted = sysColor(context, android.R.color.system_neutral1_300, Color.parseColor("#AEB8AC")),
                event = accent1,
                holiday = sysColor(context, android.R.color.system_accent2_300, Color.parseColor("#E5B68F")),
                task = sysColor(context, android.R.color.system_accent3_300, Color.parseColor("#A9C3F0")),
                todayBackground = ColorUtils.setAlphaComponent(accent1, 72),
                todayText = sysColor(context, android.R.color.system_accent1_100, Color.parseColor("#CDEBDB"))
            )
        } else {
            val panelBase = sysColor(context, android.R.color.system_neutral1_50, Color.parseColor("#FBF8F1"))
            val accent1 = sysColor(context, android.R.color.system_accent1_600, Color.parseColor("#2F6B4F"))
            WidgetPalette(
                panel = ColorUtils.setAlphaComponent(panelBase, 150),
                text = sysColor(context, android.R.color.system_neutral1_900, Color.parseColor("#1B211A")),
                muted = sysColor(context, android.R.color.system_neutral1_600, Color.parseColor("#5B665B")),
                event = accent1,
                holiday = sysColor(context, android.R.color.system_accent2_600, Color.parseColor("#8A5A36")),
                task = sysColor(context, android.R.color.system_accent3_600, Color.parseColor("#3F5F8A")),
                todayBackground = ColorUtils.setAlphaComponent(accent1, 56),
                todayText = sysColor(context, android.R.color.system_accent1_800, Color.parseColor("#234D3A"))
            )
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
    private fun readColor(context: Context, @ColorRes resId: Int, fallback: Int): Int =
        runCatching { context.getColor(resId) }.getOrDefault(fallback)

    private fun sysColor(context: Context, @ColorRes resId: Int, fallback: Int): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) readColor(context, resId, fallback) else fallback

    /**
     * Draws the translucent rounded panel. The bitmap is kept at 1 pixel per dp so the
     * RemoteViews transaction stays small; the launcher scales it to the widget size.
     */
    fun applyBackground(
        context: Context,
        views: RemoteViews,
        backgroundId: Int,
        manager: AppWidgetManager,
        widgetId: Int,
        style: WidgetStyle,
        palette: WidgetPalette,
        fallbackWidthDp: Int,
        fallbackHeightDp: Int
    ) {
        if (style.background != WidgetStyle.BACKGROUND_SEMI) {
            views.setViewVisibility(backgroundId, View.GONE)
            return
        }
        val options = manager.getAppWidgetOptions(widgetId)
        val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, fallbackWidthDp)
        val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minW)
        val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, fallbackHeightDp)
        val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minH)
        val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val widthDp = (if (portrait) minW else maxOf(maxW, minW)).coerceIn(100, 340)
        val heightDp = (if (portrait) maxOf(maxH, minH) else minH).coerceIn(40, 340)

        val bitmap = Bitmap.createBitmap(widthDp, heightDp, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.panel }
        val radius = minOf(26f, heightDp * 0.32f)
        canvas.drawRoundRect(0f, 0f, widthDp.toFloat(), heightDp.toFloat(), radius, radius, paint)
        // Soft glass sheen: a light veil at the top fades out towards the bottom.
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(
                0f,
                0f,
                0f,
                heightDp.toFloat(),
                intArrayOf(0x40FFFFFF.toInt(), 0x14FFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.45f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(0f, 0f, widthDp.toFloat(), heightDp.toFloat(), radius, radius, sheen)
        views.setImageViewBitmap(backgroundId, bitmap)
        views.setViewVisibility(backgroundId, View.VISIBLE)
    }

    fun clickIntent(context: Context, widgetId: Int, slot: Int, link: ForestDeepLink): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            DeepLinks.writeTo(this, link)
        }
        val requestCode = widgetId * 263 + slot * 17 + 11
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun relativeDayLabel(localized: Context, days: Long): String = when (days) {
        0L -> localized.getString(R.string.widget_today)
        1L -> localized.getString(R.string.widget_tomorrow)
        else -> localized.resources.getQuantityString(R.plurals.widget_in_days, days.toInt(), days.toInt())
    }

    fun nextUpLabel(localized: Context, name: String, days: Long): String = when (days) {
        0L -> localized.getString(R.string.widget_next_today, name)
        1L -> localized.getString(R.string.widget_next_tomorrow, name)
        else -> localized.getString(R.string.widget_next_in_days, name, days.toInt())
    }

    /** Earliest upcoming public holiday, commemorative day, user event or open to-do, including today. */
    fun nextUp(
        localized: Context,
        data: WidgetData,
        today: LocalDate
    ): Pair<String, Long>? {
        val horizon = today.plusYears(2)
        var bestDate: LocalDate? = null
        var bestPriority = Int.MAX_VALUE
        var bestName: String? = null

        Holidays.occurrences(today, horizon).forEach { occurrence ->
            val date = occurrence.date
            val better = bestDate == null || date.isBefore(bestDate!!) ||
                (date == bestDate && 0 < bestPriority)
            if (better) {
                bestDate = date
                bestPriority = 0
                bestName = localized.getString(occurrence.holiday.nameRes)
            }
        }
        data.events.forEach { event ->
            val rule = RepeatRules.normalize(event.repeatRule)
            val coveringToday = RepeatRules.occurrenceStartForDay(event.start(), rule, event.end(), today)
            val date = if (coveringToday != null) today else RepeatRules.nextOnOrAfter(event.start(), rule, today)
            if (date.isBefore(today)) return@forEach
            val better = bestDate == null || date.isBefore(bestDate!!) ||
                (date == bestDate && 1 < bestPriority)
            if (better) {
                bestDate = date
                bestPriority = 1
                bestName = event.title
            }
        }
        data.tasks.filter { !it.done }.forEach { task ->
            val date = task.due()
            if (date.isBefore(today)) return@forEach
            val better = bestDate == null || date.isBefore(bestDate!!) ||
                (date == bestDate && 2 < bestPriority)
            if (better) {
                bestDate = date
                bestPriority = 2
                bestName = task.title
            }
        }
        val name = bestName ?: return null
        val date = bestDate ?: return null
        val days = ChronoUnit.DAYS.between(today, date).coerceAtLeast(0)
        return nextUpLabel(localized, name, days) to days
    }

    fun buildMonthMarkers(
        data: WidgetData,
        gridStart: LocalDate,
        gridEnd: LocalDate
    ): Map<LocalDate, WidgetDayMarker> {
        val holidays = Holidays.occurrences(gridStart, gridEnd).map { it.date }.toSet()
        val events = mutableSetOf<LocalDate>()
        data.events.forEach { event ->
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
                    events += day
                    day = day.plusDays(1)
                }
            }
        }
        val tasks = data.tasks.filter { !it.done && !it.due().isBefore(gridStart) && !it.due().isAfter(gridEnd) }
            .map { it.due() }
            .toSet()

        val result = mutableMapOf<LocalDate, WidgetDayMarker>()
        var day = gridStart
        while (!day.isAfter(gridEnd)) {
            result[day] = WidgetDayMarker(
                holiday = day in holidays,
                event = day in events,
                task = day in tasks
            )
            day = day.plusDays(1)
        }
        return result
    }

    fun monthCellText(
        date: LocalDate,
        displayedMonth: java.time.YearMonth,
        today: LocalDate,
        marker: WidgetDayMarker?,
        palette: WidgetPalette
    ): SpannableStringBuilder {
        val inMonth = java.time.YearMonth.from(date) == displayedMonth
        val label = date.dayOfMonth.toString()
        val builder = SpannableStringBuilder(label)

        if (date == today) {
            builder.setSpan(
                BackgroundColorSpan(palette.todayBackground),
                0,
                label.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            builder.setSpan(StyleSpan(Typeface.BOLD), 0, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(ForegroundColorSpan(palette.todayText), 0, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        if (marker != null && marker.hasAny) {
            builder.append("\n")
            val alpha = if (inMonth) 255 else 120
            fun addDot(color: Int) {
                val start = builder.length
                builder.append("●")
                builder.setSpan(
                    ForegroundColorSpan(ColorUtils.setAlphaComponent(color, alpha)),
                    start,
                    builder.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                builder.setSpan(RelativeSizeSpan(0.55f), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (marker.holiday) addDot(palette.holiday)
            if (marker.event) addDot(palette.event)
            if (marker.task) addDot(palette.task)
        }
        return builder
    }

    fun formatTime(time: LocalTime): String = ReminderRules.formatTime(time)

    fun localeFor(context: Context): Locale = LocaleHelper.locale(context)

    fun component(context: Context, provider: Class<*>): ComponentName = ComponentName(context, provider)

    fun capitalized(text: String, locale: Locale): String = ForestDates.capitalize(text, locale)
}
