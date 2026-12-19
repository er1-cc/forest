package com.forest.app.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.forest.app.R
import com.forest.app.data.EventEntity
import com.forest.app.data.LocaleHelper
import com.forest.app.domain.DeepLinks
import com.forest.app.domain.EventColors
import com.forest.app.domain.ForestDates
import com.forest.app.domain.ForestDeepLink
import com.forest.app.domain.Holidays
import com.forest.app.domain.RepeatRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

data class TodayRow(
    val text: String,
    val dotColor: Int,
    val link: ForestDeepLink
)

private fun eventDayLabel(
    event: EventEntity,
    day: LocalDate,
    localized: Context,
    locale: Locale,
    allDayLabel: String
): String {
    if (event.allDay) return allDayLabel
    val rule = RepeatRules.normalize(event.repeatRule)
    val occurrenceStart = RepeatRules.occurrenceStartForDay(event.start(), rule, event.end(), day)
        ?: return event.startLocalTime()?.let { WidgetSupport.formatTime(it) } ?: allDayLabel
    val duration = ChronoUnit.DAYS.between(event.start(), event.end()).coerceAtLeast(0)
    val occurrenceEnd = occurrenceStart.plusDays(duration)
    val startTime = if (day == occurrenceStart) event.startLocalTime() else null
    val endTime = if (day == occurrenceEnd) event.endLocalTime() else null
    return when {
        startTime != null && endTime != null && occurrenceStart == occurrenceEnd ->
            "${WidgetSupport.formatTime(startTime)}–${WidgetSupport.formatTime(endTime)}"
        startTime != null -> WidgetSupport.formatTime(startTime)
        endTime != null -> localized.getString(R.string.calendar_until, WidgetSupport.formatTime(endTime))
        else -> localized.getString(
            R.string.calendar_until,
            ForestDates.shortDate(occurrenceEnd, locale, includeYear = occurrenceEnd.year != day.year)
        )
    }
}

private data class UpcomingCandidate(
    val date: LocalDate,
    val timed: Boolean,
    val time: String,
    val order: Int,
    val title: String,
    val dotColor: Int,
    val link: ForestDeepLink
)

class TodayWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            appWidgetIds.forEach { updateWidget(appContext, appWidgetManager, it) }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            updateWidget(appContext, appWidgetManager, appWidgetId)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetStyleStore.remove(context, it) }
    }

    companion object {
        private val rowIds = intArrayOf(R.id.widget_row_0, R.id.widget_row_1, R.id.widget_row_2)
        private val textIds = intArrayOf(R.id.widget_row_text_0, R.id.widget_row_text_1, R.id.widget_row_text_2)
        private val dotIds = intArrayOf(R.id.widget_row_dot_0, R.id.widget_row_dot_1, R.id.widget_row_dot_2)

        suspend fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, TodayWidgetProvider::class.java))
            ids.forEach { updateWidget(appContext, manager, it) }
        }

        /** Builds up to 3 rows: today's items first, then the next upcoming items. */
        suspend fun buildRows(appContext: Context, style: WidgetStyle): List<TodayRow> {
            val data = WidgetSupport.loadData(appContext)
            val localized = LocaleHelper.localized(appContext)
            val locale = LocaleHelper.locale(appContext)
            val palette = WidgetSupport.palette(
                appContext, style, WidgetSupport.isSystemDark(appContext),
                data.settings.dynamicColor, data.settings.accent
            )
            val today = data.today
            val tomorrow = today.plusDays(1)
            val allDayLabel = localized.getString(R.string.widget_all_day)
            val includeHolidays = style.todayShow != WidgetStyle.SHOW_TASKS
            val includeEvents = style.todayShow != WidgetStyle.SHOW_TASKS
            val includeTasks = style.todayShow != WidgetStyle.SHOW_EVENTS
            val rows = mutableListOf<TodayRow>()

            // Holidays first, then events, then to-dos for today.
            if (includeHolidays) {
                Holidays.onDate(today)
                    .sortedWith(compareBy({ it.holiday.kind.ordinal }, { it.holiday.id }))
                    .forEach { occurrence ->
                        rows += TodayRow(
                            text = "$allDayLabel · ${localized.getString(occurrence.holiday.nameRes)}",
                            dotColor = palette.holiday,
                            link = ForestDeepLink(
                                dest = DeepLinks.HOLIDAY,
                                holidayId = occurrence.holiday.id,
                                date = today.toString()
                            )
                        )
                    }
            }

            if (includeEvents) {
                data.events.filter { it.spans(today) }
                    .sortedWith(compareBy({ eventTimeOnDay(it, today) ?: "" }, { it.title.lowercase(locale) }))
                    .forEach { event ->
                        val label = eventDayLabel(event, today, localized, locale, allDayLabel)
                        rows += TodayRow(
                            text = "$label · ${event.title}",
                            dotColor = EventColors.argb(event.color) ?: palette.event,
                            link = ForestDeepLink(dest = DeepLinks.EVENT, id = event.id)
                        )
                    }
            }

            if (includeTasks) {
                data.tasks.filter { !it.done && it.due() == today }
                    .sortedWith(compareBy({ it.dueTime ?: "" }, { it.title.lowercase(locale) }))
                    .forEach { task ->
                        val label = task.dueLocalTime()?.let { WidgetSupport.formatTime(it) } ?: allDayLabel
                        rows += TodayRow(
                            text = "$label · ${task.title}",
                            dotColor = palette.task,
                            link = ForestDeepLink(dest = DeepLinks.TASK, id = task.id)
                        )
                    }
            }

            val todayRows = rows.take(3)
            val finalRows = todayRows.toMutableList()

            if (finalRows.size < 3) {
                val horizon = today.plusDays(366)
                val candidates = mutableListOf<UpcomingCandidate>()

                if (includeHolidays) {
                    Holidays.occurrences(tomorrow, horizon).forEach { occurrence ->
                        candidates += UpcomingCandidate(
                            date = occurrence.date,
                            timed = false,
                            time = "",
                            order = 0,
                            title = localized.getString(occurrence.holiday.nameRes),
                            dotColor = palette.holiday,
                            link = ForestDeepLink(
                                dest = DeepLinks.HOLIDAY,
                                holidayId = occurrence.holiday.id,
                                date = occurrence.date.toString()
                            )
                        )
                    }
                }

                if (includeEvents) {
                    data.events.forEach { event ->
                        val rule = RepeatRules.normalize(event.repeatRule)
                        val covering = RepeatRules.occurrenceStartForDay(event.start(), rule, event.end(), tomorrow)
                        val nextStart = RepeatRules.nextOnOrAfter(event.start(), rule, tomorrow)
                        val date = if (covering != null) tomorrow else nextStart
                        if (date.isBefore(tomorrow) || date.isAfter(horizon)) return@forEach
                        val occurrenceStart = covering ?: nextStart
                        val timed = date == occurrenceStart && !event.allDay && event.startLocalTime() != null
                        candidates += UpcomingCandidate(
                            date = date,
                            timed = timed,
                            time = if (timed) event.startTime ?: "" else "",
                            order = 1,
                            title = event.title,
                            dotColor = EventColors.argb(event.color) ?: palette.event,
                            link = ForestDeepLink(dest = DeepLinks.EVENT, id = event.id)
                        )
                    }
                }

                if (includeTasks) {
                    data.tasks.filter { !it.done && !it.due().isBefore(tomorrow) && !it.due().isAfter(horizon) }
                        .forEach { task ->
                            candidates += UpcomingCandidate(
                                date = task.due(),
                                timed = task.dueLocalTime() != null,
                                time = task.dueTime ?: "",
                                order = 2,
                                title = task.title,
                                dotColor = palette.task,
                                link = ForestDeepLink(dest = DeepLinks.TASK, id = task.id)
                            )
                        }
                }

                candidates.sortedWith(
                    compareBy(
                        { it.date },
                        { if (it.timed) 1 else 0 },
                        { it.time },
                        { it.order },
                        { it.title.lowercase(locale) }
                    )
                ).take(3 - finalRows.size).forEach { candidate ->
                    val days = ChronoUnit.DAYS.between(today, candidate.date).coerceAtLeast(0)
                    finalRows += TodayRow(
                        text = "${WidgetSupport.relativeDayLabel(localized, days)} · ${candidate.title}",
                        dotColor = candidate.dotColor,
                        link = candidate.link
                    )
                }
            }
            return finalRows
        }

        suspend fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val appContext = context.applicationContext
            val data = WidgetSupport.loadData(appContext)
            val localized = LocaleHelper.localized(appContext)
            val locale = LocaleHelper.locale(context)
            val style = WidgetStyleStore.get(appContext, widgetId)
            val palette = WidgetSupport.palette(
                appContext, style, WidgetSupport.isSystemDark(appContext),
                data.settings.dynamicColor, data.settings.accent
            )
            val today = data.today
            val finalRows = buildRows(appContext, style)

            val views = RemoteViews(appContext.packageName, R.layout.widget_today)
            WidgetSupport.applyBackground(
                context = appContext,
                views = views,
                backgroundId = R.id.widget_bg,
                manager = manager,
                widgetId = widgetId,
                style = style,
                palette = palette,
                fallbackWidthDp = 270,
                fallbackHeightDp = 125
            )

            views.setTextViewText(R.id.widget_date, ForestDates.weekdayDate(today, locale))
            views.setTextColor(R.id.widget_date, palette.text)
            views.setTextViewText(R.id.widget_add, "+")
            views.setTextColor(R.id.widget_add, palette.text)
            views.setContentDescription(R.id.widget_add, localized.getString(R.string.widget_add_desc))
            views.setOnClickPendingIntent(
                R.id.widget_add,
                WidgetSupport.clickIntent(appContext, widgetId, 20, DeepLinks.newTask())
            )
            views.setTextViewText(R.id.widget_add_event, "+ event")
            views.setTextColor(R.id.widget_add_event, palette.text)
            views.setContentDescription(R.id.widget_add_event, localized.getString(R.string.widget_add_event_desc))
            views.setOnClickPendingIntent(
                R.id.widget_add_event,
                WidgetSupport.clickIntent(appContext, widgetId, 21, DeepLinks.newEvent())
            )

            val nextLabel = WidgetSupport.nextUp(localized, data, today)?.first
                ?: localized.getString(R.string.widget_next_none)
            views.setTextViewText(R.id.widget_next, nextLabel)
            views.setTextColor(R.id.widget_next, palette.muted)
            views.setOnClickPendingIntent(
                R.id.widget_root,
                WidgetSupport.clickIntent(appContext, widgetId, 1, DeepLinks.day(today))
            )

            for (index in 0..2) {
                if (index < finalRows.size) {
                    val row = finalRows[index]
                    views.setViewVisibility(rowIds[index], View.VISIBLE)
                    views.setTextViewText(textIds[index], row.text)
                    views.setTextColor(textIds[index], palette.text)
                    views.setTextColor(dotIds[index], row.dotColor)
                    views.setOnClickPendingIntent(
                        rowIds[index],
                        WidgetSupport.clickIntent(appContext, widgetId, 10 + index, row.link)
                    )
                } else {
                    views.setViewVisibility(rowIds[index], View.GONE)
                }
            }

            if (finalRows.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                views.setTextColor(R.id.widget_empty, palette.muted)
            } else {
                views.setViewVisibility(R.id.widget_empty, View.GONE)
            }

            manager.updateAppWidget(widgetId, views)
        }

        suspend fun updateSmallWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val appContext = context.applicationContext
            val localized = LocaleHelper.localized(appContext)
            val style = WidgetStyleStore.get(appContext, widgetId)
            val smallSettings = WidgetSupport.loadData(appContext).settings
            val palette = WidgetSupport.palette(
                appContext, style, WidgetSupport.isSystemDark(appContext),
                smallSettings.dynamicColor, smallSettings.accent
            )
            val today = LocalDate.now()
            val row = buildRows(appContext, style).firstOrNull()

            val views = RemoteViews(appContext.packageName, R.layout.widget_today_small)
            WidgetSupport.applyBackground(
                context = appContext,
                views = views,
                backgroundId = R.id.widget_small_bg,
                manager = manager,
                widgetId = widgetId,
                style = style,
                palette = palette,
                fallbackWidthDp = 130,
                fallbackHeightDp = 50
            )

            views.setOnClickPendingIntent(
                R.id.widget_small_root,
                WidgetSupport.clickIntent(appContext, widgetId, 1, DeepLinks.day(today))
            )
            views.setTextViewText(R.id.widget_small_add, "+")
            views.setTextColor(R.id.widget_small_add, palette.text)
            views.setContentDescription(R.id.widget_small_add, localized.getString(R.string.widget_add_desc))
            views.setOnClickPendingIntent(
                R.id.widget_small_add,
                WidgetSupport.clickIntent(appContext, widgetId, 20, DeepLinks.newTask())
            )

            if (row != null) {
                views.setTextViewText(R.id.widget_small_text, row.text)
                views.setTextColor(R.id.widget_small_text, palette.text)
                views.setTextColor(R.id.widget_small_dot, row.dotColor)
                views.setViewVisibility(R.id.widget_small_dot, View.VISIBLE)
                views.setOnClickPendingIntent(
                    R.id.widget_small_row,
                    WidgetSupport.clickIntent(appContext, widgetId, 10, row.link)
                )
            } else {
                views.setTextViewText(R.id.widget_small_text, localized.getString(R.string.widget_no_plans))
                views.setTextColor(R.id.widget_small_text, palette.muted)
                views.setViewVisibility(R.id.widget_small_dot, View.GONE)
                views.setOnClickPendingIntent(
                    R.id.widget_small_row,
                    WidgetSupport.clickIntent(appContext, widgetId, 10, DeepLinks.day(today))
                )
            }

            manager.updateAppWidget(widgetId, views)
        }

        private fun eventTimeOnDay(event: com.forest.app.data.EventEntity, day: LocalDate): java.time.LocalTime? {
            if (event.allDay) return null
            val occurrenceStart = RepeatRules.occurrenceStartForDay(
                event.start(),
                RepeatRules.normalize(event.repeatRule),
                event.end(),
                day
            ) ?: return null
            if (occurrenceStart != day) return null
            return event.startLocalTime()
        }
    }
}

/** Compact 2x1 Today widget: first row plus a "+" button. */
class TodaySmallWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            appWidgetIds.forEach { TodayWidgetProvider.updateSmallWidget(appContext, appWidgetManager, it) }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            TodayWidgetProvider.updateSmallWidget(appContext, appWidgetManager, appWidgetId)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetStyleStore.remove(context, it) }
    }

    companion object {
        suspend fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, TodaySmallWidgetProvider::class.java))
            ids.forEach { TodayWidgetProvider.updateSmallWidget(appContext, manager, it) }
        }
    }
}
