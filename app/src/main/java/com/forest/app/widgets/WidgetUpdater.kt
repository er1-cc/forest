package com.forest.app.widgets

import android.content.Context

object WidgetUpdater {
    suspend fun updateAll(context: Context) {
        val appContext = context.applicationContext
        TodayWidgetProvider.updateAllWidgets(appContext)
        MonthWidgetProvider.updateAllWidgets(appContext)
    }
}
