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
import com.forest.app.domain.RepeatRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val key = intent.getStringExtra(NotificationHelper.EXTRA_ALARM_KEY) ?: return
        val appContext = context.applicationContext

        if (action == NotificationHelper.ACTION_NOTIFICATION_SNOOZE) {
            val minutes = intent.getIntExtra(NotificationHelper.EXTRA_SNOOZE_MINUTES, 60)
            NotificationHelper.cancel(appContext, key)
            if (minutes <= 0) ReminderScheduler.scheduleSnoozeMorning(appContext, key)
            else ReminderScheduler.scheduleSnooze(appContext, key, minutes.toLong())
            return
        }
        if (action != NotificationHelper.ACTION_REMINDER && action != NotificationHelper.ACTION_NOTIFICATION_DONE) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    NotificationHelper.ACTION_REMINDER -> {
                        if (!intent.getBooleanExtra(EXTRA_SNOOZED, false)) {
                            AlarmStore.remove(appContext, key)
                        }
                        val target = AlarmTarget.parse(key) ?: return@launch
                        val content = resolveContent(appContext, target) ?: return@launch
                        NotificationHelper.notify(appContext, key, content)
                    }

                    NotificationHelper.ACTION_NOTIFICATION_DONE -> {
                        val target = AlarmTarget.parse(key)
                        if (target is AlarmTarget.Task) {
                            val db = ForestDatabase.get(appContext)
                            val task = db.taskDao().getById(target.id)
                            if (task != null && !task.done) {
                                val now = System.currentTimeMillis()
                                val rule = RepeatRules.normalize(task.repeatRule)
                                if (rule == RepeatRules.NONE) {
                                    db.taskDao().update(
                                        task.copy(done = true, completedAt = now, updatedAt = now)
                                    )
                                } else {
                                    val next = RepeatRules.advanceTaskDate(task.due(), rule, LocalDate.now())
                                    db.taskDao().update(
                                        task.copy(
                                            dueDate = next.toString(),
                                            done = false,
                                            completedAt = null,
                                            updatedAt = now
                                        )
                                    )
                                }
                            }
                        }
                        NotificationHelper.cancel(appContext, key)
                        ReminderScheduler.refreshAll(appContext)
                    }
                }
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
                val occurrenceDate = target.date ?: event.start()
                val rule = RepeatRules.normalize(event.repeatRule)
                val validOccurrence = if (rule == RepeatRules.NONE) {
                    occurrenceDate == event.start()
                } else {
                    RepeatRules.occursOn(event.start(), rule, occurrenceDate)
                }
                if (!validOccurrence) return null
                val time = event.startLocalTime()
                val allDay = event.allDay || time == null
                NotificationContent(
                    kind = NotificationKind.EVENT,
                    title = event.title,
                    lead = lead,
                    allDay = allDay,
                    date = occurrenceDate,
                    time = if (allDay) null else time,
                    destination = ForestDeepLink(dest = DeepLinks.EVENT, id = event.id)
                )
            }

            is AlarmTarget.Task -> {
                val task = db.taskDao().getById(target.id) ?: return null
                if (task.done || !task.notifyEnabled) return null
                val occurrenceDate = target.date ?: task.due()
                if (occurrenceDate != task.due()) return null
                val lead = ReminderRules.decode(task.offsets).firstOrNull { it.token == target.token } ?: return null
                val time = task.dueLocalTime()
                NotificationContent(
                    kind = NotificationKind.TASK,
                    title = task.title,
                    lead = lead,
                    allDay = time == null,
                    date = occurrenceDate,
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

    companion object {
        const val EXTRA_SNOOZED = "snoozed"
    }
}
