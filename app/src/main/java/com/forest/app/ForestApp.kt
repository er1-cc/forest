package com.forest.app

import android.app.Application
import com.forest.app.data.ForestDatabase
import com.forest.app.data.SettingsRepository
import com.forest.app.reminders.NotificationHelper
import com.forest.app.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: android.content.Context) {
    val database: ForestDatabase = ForestDatabase.get(context)
    val settings: SettingsRepository = SettingsRepository(context)
    val scheduler: ReminderScheduler = ReminderScheduler(context)
}

class ForestApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Runs work that must finish even if the screen that started it is recreated. */
    fun launchBackground(block: suspend () -> Unit) {
        appScope.launch { block() }
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannel(this)
        appScope.launch {
            runCatching { ReminderScheduler.refreshAll(this@ForestApp) }
        }
    }
}
