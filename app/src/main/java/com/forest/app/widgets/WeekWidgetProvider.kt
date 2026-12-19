package com.forest.app.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.graphics.Typeface
import android.widget.RemoteViews
import com.forest.app.R
import com.forest.app.data.AppSettings
import com.forest.app.data.LocaleHelper
import com.forest.app.domain.DeepLinks
import com.forest.app.domain.ForestDates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle

class WeekWidgetProvider : AppWidgetProvider() {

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
        private val cellIds = intArrayOf(
            R.id.week_cell_0, R.id.week_cell_1, R.id.week_cell_2, R.id.week_cell_3,
            R.id.week_cell_4, R.id.week_cell_5, R.id.week_cell_6
        )

        suspend fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, WeekWidgetProvider::class.java))
            ids.forEach { updateWidget(appContext, manager, it) }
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
            val sundayFirst = data.settings.weekStart == AppSettings.WEEK_START_SUNDAY
            val today = data.today
            val offset = ForestDates.weekStartOffset(today.dayOfWeek, sundayFirst)
            val weekStart = today.minusDays(offset.toLong())
            val weekEnd = weekStart.plusDays(6)
            val markers = WidgetSupport.buildMonthMarkers(data, weekStart, weekEnd)

            val views = RemoteViews(appContext.packageName, R.layout.widget_week)
            WidgetSupport.applyBackground(
                context = appContext,
                views = views,
                backgroundId = R.id.week_bg,
                manager = manager,
                widgetId = widgetId,
                style = style,
                palette = palette,
                fallbackWidthDp = 270,
                fallbackHeightDp = 125
            )

            val startLabel = ForestDates.shortDate(weekStart, locale, includeYear = weekStart.year != today.year)
            val endLabel = ForestDates.shortDate(weekEnd, locale, includeYear = weekEnd.year != today.year)
            views.setTextViewText(R.id.week_title, "$startLabel – $endLabel")
            views.setTextColor(R.id.week_title, palette.text)
            val tapLink = if (style.monthTap == WidgetStyle.TAP_AGENDA) DeepLinks.agenda() else DeepLinks.day(today)
            views.setOnClickPendingIntent(
                R.id.week_root,
                WidgetSupport.clickIntent(appContext, widgetId, 1, tapLink)
            )
            views.setOnClickPendingIntent(
                R.id.week_title,
                WidgetSupport.clickIntent(appContext, widgetId, 2, tapLink)
            )

            for (index in 0..6) {
                val date = weekStart.plusDays(index.toLong())
                views.setTextViewText(cellIds[index], cellText(date, today, markers[date], palette, locale))
                views.setTextColor(cellIds[index], palette.text)
                views.setOnClickPendingIntent(
                    cellIds[index],
                    WidgetSupport.clickIntent(appContext, widgetId, 100 + index, DeepLinks.day(date))
                )
            }

            manager.updateAppWidget(widgetId, views)
        }

        private fun cellText(
            date: LocalDate,
            today: LocalDate,
            marker: WidgetDayMarker?,
            palette: WidgetPalette,
            locale: java.util.Locale
        ): CharSequence {
            val builder = SpannableStringBuilder()
            val letter = date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale).uppercase(locale)
            val letterStart = builder.length
            builder.append(letter)
            builder.setSpan(
                ForegroundColorSpan(palette.muted),
                letterStart,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            builder.append("\n")
            val dayStart = builder.length
            builder.append(date.dayOfMonth.toString())
            if (date == today) {
                builder.setSpan(
                    BackgroundColorSpan(palette.todayBackground),
                    dayStart,
                    builder.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                builder.setSpan(
                    StyleSpan(Typeface.BOLD),
                    dayStart,
                    builder.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                builder.setSpan(
                    ForegroundColorSpan(palette.todayText),
                    dayStart,
                    builder.length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            if (marker != null && marker.hasAny) {
                builder.append("\n")
                fun dot(color: Int) {
                    val start = builder.length
                    builder.append("●")
                    builder.setSpan(
                        ForegroundColorSpan(color),
                        start,
                        builder.length,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                if (marker.holiday) dot(palette.holiday)
                if (marker.event) dot(palette.event)
                if (marker.task) dot(palette.task)
            }
            return builder
        }
    }
}
