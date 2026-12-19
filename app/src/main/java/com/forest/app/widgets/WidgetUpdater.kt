package com.forest.app.widgets

import android.content.Context

object WidgetUpdater {
    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        TodayWidgetProvider.updateAllWidgets(appContext)
        TodaySmallWidgetProvider.updateAllWidgets(appContext)
        WeekWidgetProvider.updateAllWidgets(appContext)
        MonthWidgetProvider.updateAllWidgets(appContext)
        MonthSmallWidgetProvider.updateAllWidgets(appContext)
    }
}
