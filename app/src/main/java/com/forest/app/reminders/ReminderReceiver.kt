package com.forest.app.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.forest.app.data.ForestDatabase
import com.forest.app.data.LocaleHelper
import com.forest.app.data.SettingsRepository
import com.forest.app.domain.DeepLinks
import com.forest.app.domain.ForestDeepLink
import com.forest.app.domain.Holidays
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.ReminderSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotificationHelper.ACTION_REMINDER) return
        val key = intent.getStringExtra(NotificationHelper.EXTRA_ALARM_KEY) ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlarmStore.remove(appContext, key)
                val target = AlarmTarget.parse(key) ?: return@launch
                val content = resolveContent(appContext, target) ?: return@launch
                NotificationHelper.notify(appContext, key, content)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun resolveContent(context: Context, target: AlarmTarget): NotificationContent? {
        val db = ForestDatabase.get(context)
        return when (target) {
            is AlarmTarget.Event -> {
                val event = db.eventDao().getById(target.id) ?: return null
                if (!event.notifyEnabled) return null
                val lead = ReminderRules.decode(event.offsets).firstOrNull { it.token == target.token } ?: return null
                val time = event.startLocalTime()
                val allDay = event.allDay || time == null
                NotificationContent(
                    kind = NotificationKind.EVENT,
                    title = event.title,
                    lead = lead,
                    allDay = allDay,
                    date = event.start(),
                    time = if (allDay) null else time,
                    destination = ForestDeepLink(dest = DeepLinks.EVENT, id = event.id)
                )
            }

            is AlarmTarget.Task -> {
                val task = db.taskDao().getById(target.id) ?: return null
                if (task.done || !task.notifyEnabled) return null
                val lead = ReminderRules.decode(task.offsets).firstOrNull { it.token == target.token } ?: return null
                val time = task.dueLocalTime()
                NotificationContent(
                    kind = NotificationKind.TASK,
                    title = task.title,
                    lead = lead,
                    allDay = time == null,
                    date = task.due(),
                    time = time,
                    isTask = true,
                    destination = ForestDeepLink(dest = DeepLinks.TASK, id = task.id)
                )
            }

            is AlarmTarget.Holiday -> {
                val holiday = Holidays.byId(target.holidayId) ?: return null
                if (Holidays.dateFor(holiday, target.date.year) != target.date) return null
                val pref = db.holidayPrefDao().getById(holiday.id)
                val settings = SettingsRepository(context).get()
                val spec = pref?.reminderSpec() ?: ReminderSpec(
                    enabled = true,
                    offsets = settings.defaultOffsets,
                    reminderTime = settings.defaultTime
                )
                if (!spec.enabled) return null
                val lead = ReminderRules.decode(spec.offsets).firstOrNull { it.token == target.token } ?: return null
                val localized = LocaleHelper.localized(context)
                NotificationContent(
                    kind = NotificationKind.HOLIDAY,
                    title = localized.getString(holiday.nameRes),
                    lead = lead,
                    allDay = true,
                    date = target.date,
                    holidayKind = holiday.kind,
                    destination = ForestDeepLink(
                        dest = DeepLinks.HOLIDAY,
                        holidayId = holiday.id,
                        date = target.date.toString()
                    )
                )
            }
        }
    }
}
