package com.forest.app.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.forest.app.R
import com.forest.app.data.LocaleHelper
import com.forest.app.domain.DeepLinks
import com.forest.app.domain.ForestDates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

class MonthWidgetProvider : AppWidgetProvider() {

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
        private val weekdayIds = intArrayOf(
            R.id.month_wd_0, R.id.month_wd_1, R.id.month_wd_2, R.id.month_wd_3,
            R.id.month_wd_4, R.id.month_wd_5, R.id.month_wd_6
        )

        private val dayIds = intArrayOf(
            R.id.month_day_0, R.id.month_day_1, R.id.month_day_2, R.id.month_day_3,
            R.id.month_day_4, R.id.month_day_5, R.id.month_day_6,
            R.id.month_day_7, R.id.month_day_8, R.id.month_day_9, R.id.month_day_10,
            R.id.month_day_11, R.id.month_day_12, R.id.month_day_13,
            R.id.month_day_14, R.id.month_day_15, R.id.month_day_16, R.id.month_day_17,
            R.id.month_day_18, R.id.month_day_19, R.id.month_day_20,
            R.id.month_day_21, R.id.month_day_22, R.id.month_day_23, R.id.month_day_24,
            R.id.month_day_25, R.id.month_day_26, R.id.month_day_27,
            R.id.month_day_28, R.id.month_day_29, R.id.month_day_30, R.id.month_day_31,
            R.id.month_day_32, R.id.month_day_33, R.id.month_day_34,
            R.id.month_day_35, R.id.month_day_36, R.id.month_day_37, R.id.month_day_38,
            R.id.month_day_39, R.id.month_day_40, R.id.month_day_41
        )

        suspend fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, MonthWidgetProvider::class.java))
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
            val sundayFirst = data.settings.weekStart == com.forest.app.data.AppSettings.WEEK_START_SUNDAY

            val today = data.today
            val displayedMonth = YearMonth.from(today)
            val first = displayedMonth.atDay(1)
            val gridStart = ForestDates.monthGridStart(first, sundayFirst)
            val gridEnd = gridStart.plusDays(41)
            val markers = WidgetSupport.buildMonthMarkers(data, gridStart, gridEnd)

            val views = RemoteViews(appContext.packageName, R.layout.widget_month)
            WidgetSupport.applyBackground(
                context = appContext,
                views = views,
                backgroundId = R.id.month_bg,
                manager = manager,
                widgetId = widgetId,
                style = style,
                palette = palette,
                fallbackWidthDp = 280,
                fallbackHeightDp = 265
            )

            views.setTextViewText(R.id.month_title, ForestDates.monthYear(displayedMonth, locale))
            views.setTextColor(R.id.month_title, palette.text)
            val todayLink = DeepLinks.day(today)
            val tapLink = if (style.monthTap == WidgetStyle.TAP_AGENDA) DeepLinks.agenda() else todayLink
            views.setOnClickPendingIntent(
                R.id.month_root,
                WidgetSupport.clickIntent(appContext, widgetId, 1, tapLink)
            )
            views.setOnClickPendingIntent(
                R.id.month_title,
                WidgetSupport.clickIntent(appContext, widgetId, 2, tapLink)
            )

            ForestDates.weekDays(sundayFirst).forEachIndexed { index, day ->
                val label = day.getDisplayName(TextStyle.NARROW, locale).uppercase(locale)
                views.setTextViewText(weekdayIds[index], label)
                views.setTextColor(weekdayIds[index], palette.muted)
            }

            for (index in 0..41) {
                val date = gridStart.plusDays(index.toLong())
                val inMonth = YearMonth.from(date) == displayedMonth
                val cellColor = when {
                    date == today -> palette.todayText
                    inMonth -> palette.text
                    else -> ColorUtils.setAlphaComponent(palette.muted, 140)
                }
                val text = WidgetSupport.monthCellText(
                    date = date,
                    displayedMonth = displayedMonth,
                    today = today,
                    marker = markers[date],
                    palette = palette
                )
                views.setTextColor(dayIds[index], cellColor)
                views.setCharSequence(dayIds[index], "setText", text)
                views.setOnClickPendingIntent(
                    dayIds[index],
                    WidgetSupport.clickIntent(appContext, widgetId, 100 + index, DeepLinks.day(date))
                )
            }

            val footer = WidgetSupport.nextUp(localized, data, today)?.first
                ?: localized.getString(R.string.widget_next_none)
            views.setTextViewText(R.id.month_footer, footer)
            views.setTextColor(R.id.month_footer, palette.muted)
            views.setOnClickPendingIntent(
                R.id.month_footer,
                WidgetSupport.clickIntent(appContext, widgetId, 3, tapLink)
            )

            manager.updateAppWidget(widgetId, views)
        }
    }
}
