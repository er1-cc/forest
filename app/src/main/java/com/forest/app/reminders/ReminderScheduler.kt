package com.forest.app.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.forest.app.data.ForestDatabase
import com.forest.app.data.SettingsRepository
import com.forest.app.domain.Holidays
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.ReminderSpec
import com.forest.app.domain.RepeatRules
import com.forest.app.widgets.WidgetUpdater
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderScheduler(context: Context) {
    private val appContext = context.applicationContext

    /** Cancels all tracked alarms and schedules every enabled future reminder again. */
    suspend fun syncAll() = syncMutex.withLock {
        NotificationHelper.ensureChannel(appContext)
        val alarmManager = appContext.getSystemService(AlarmManager::class.java)

        // Cancel the old set first so edits and deletions never leave a duplicate alarm.
        AlarmStore.keys(appContext).forEach { cancelAlarm(alarmManager, it) }
        AlarmStore.clear(appContext)

        val now = ZonedDateTime.now()
        val zone = ZoneId.systemDefault()
        val today = now.toLocalDate()
        val horizon = today.plusDays(REPEAT_HORIZON_DAYS)
        val scheduleUntil = now.plusDays(REPEAT_SCHEDULE_WINDOW_DAYS)
        val db = ForestDatabase.get(appContext)
        val settings = SettingsRepository(appContext).get()

        db.eventDao().getAll().forEach { event ->
            if (!event.notifyEnabled) return@forEach
            val time = event.startLocalTime()
            val allDay = event.allDay || time == null
            val rule = RepeatRules.normalize(event.repeatRule)
            val occurrenceDates = if (rule == RepeatRules.NONE) {
                listOf(event.start())
            } else {
                RepeatRules.occurrenceStarts(
                    start = event.start(),
                    rule = rule,
                    from = today,
                    to = horizon,
                    limit = REPEAT_OCCURRENCE_LIMIT
                )
            }
            occurrenceDates.forEach { occurrenceDate ->
                ReminderRules.triggers(
                    date = occurrenceDate,
                    time = time,
                    allDay = allDay,
                    spec = event.reminderSpec(),
                    zone = zone,
                    now = now
                ).filter { rule == RepeatRules.NONE || it.at.isBefore(scheduleUntil) }.forEach { trigger ->
                    val key = AlarmTarget.Event(event.id, occurrenceDate, trigger.token).encode()
                    scheduleAlarm(alarmManager, key, trigger.at.toInstant().toEpochMilli())
                }
            }
        }

        db.taskDao().getAll().forEach { task ->
            if (task.done || !task.notifyEnabled) return@forEach
            val time = task.dueLocalTime()
            ReminderRules.triggers(
                date = task.due(),
                time = time,
                allDay = time == null,
                spec = task.reminderSpec(),
                zone = zone,
                now = now
            ).forEach { trigger ->
                val key = AlarmTarget.Task(task.id, task.due(), trigger.token).encode()
                scheduleAlarm(alarmManager, key, trigger.at.toInstant().toEpochMilli())
            }
        }

        // Holidays repeat every year. Look far enough ahead for the longest reminder lead time,
        // so a 365-day reminder for next year's holiday is set in good time.
        val holidayPrefs = db.holidayPrefDao().getAll().associateBy { it.holidayId }
        val end = today.plusDays(REPEAT_HORIZON_DAYS)
        Holidays.occurrences(today, end).forEach { occurrence ->
            val pref = holidayPrefs[occurrence.holiday.id]
            val spec = pref?.reminderSpec() ?: ReminderSpec(
                enabled = true,
                offsets = settings.defaultOffsets,
                reminderTime = settings.defaultTime
            )
            if (!spec.enabled) return@forEach
            ReminderRules.triggers(
                date = occurrence.date,
                time = null,
                allDay = true,
                spec = spec,
                zone = zone,
                now = now
            ).forEach { trigger ->
                val key = AlarmTarget.Holiday(occurrence.holiday.id, occurrence.date, trigger.token).encode()
                scheduleAlarm(alarmManager, key, trigger.at.toInstant().toEpochMilli())
            }
        }

        scheduleMidnightRefresh(appContext)
    }

    private fun cancelAlarm(alarmManager: AlarmManager, key: String) {
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            action = NotificationHelper.ACTION_REMINDER
        }
        val pending = PendingIntent.getBroadcast(
            appContext,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            alarmManager.cancel(pending)
            pending.cancel()
        }
    }

    private fun scheduleAlarm(alarmManager: AlarmManager, key: String, triggerAtMillis: Long) {
        if (triggerAtMillis <= System.currentTimeMillis()) return
        val intent = Intent(appContext, ReminderReceiver::class.java).apply {
            action = NotificationHelper.ACTION_REMINDER
            putExtra(NotificationHelper.EXTRA_ALARM_KEY, key)
        }
        val pending = PendingIntent.getBroadcast(
            appContext,
            key.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            if (canScheduleExact(appContext)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
                }
            } else {
                setInexact(alarmManager, triggerAtMillis, pending)
            }
            AlarmStore.add(appContext, key)
        } catch (_: SecurityException) {
            // Exact alarm access can be removed at any time. Fall back to a normal alarm.
            try {
                setInexact(alarmManager, triggerAtMillis, pending)
                AlarmStore.add(appContext, key)
            } catch (_: SecurityException) {
                // Nothing else we can do; the app warns the user in Settings.
            }
        }
    }

    private fun setInexact(alarmManager: AlarmManager, triggerAtMillis: Long, pending: PendingIntent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    companion object {
        private val syncMutex = Mutex()
        private const val MIDNIGHT_REQUEST_CODE = 0x4D4944 // "MID"
        // The longest reminder lead is 365 days, plus 7 days for hour-based lead times.
        private const val REPEAT_HORIZON_DAYS = 372L
        private const val REPEAT_OCCURRENCE_LIMIT = 400
        private const val REPEAT_SCHEDULE_WINDOW_DAYS = 32L
        const val SNOOZE_MINUTES = 60L

        fun canScheduleExact(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
            return alarmManager.canScheduleExactAlarms()
        }

        /** Sets one extra alarm for a snoozed notification. The original item is not changed. */
        fun scheduleSnooze(context: Context, alarmKey: String, delayMinutes: Long = SNOOZE_MINUTES) {
            scheduleSnoozeAt(context, alarmKey, System.currentTimeMillis() + delayMinutes * 60_000L)
        }

        /** Snoozes until 09:00 on the next day. */
        fun scheduleSnoozeMorning(context: Context, alarmKey: String) {
            val zone = ZoneId.systemDefault()
            val now = ZonedDateTime.now(zone)
            var target = now.toLocalDate().plusDays(1).atTime(9, 0).atZone(zone)
            if (!target.isAfter(now)) target = target.plusDays(1)
            scheduleSnoozeAt(context, alarmKey, target.toInstant().toEpochMilli())
        }

        private fun scheduleSnoozeAt(context: Context, alarmKey: String, triggerAt: Long) {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
            val snoozeKey = alarmKey + "|snooze|" + triggerAt
            val intent = Intent(appContext, ReminderReceiver::class.java).apply {
                action = NotificationHelper.ACTION_REMINDER
                putExtra(NotificationHelper.EXTRA_ALARM_KEY, alarmKey)
                putExtra(ReminderReceiver.EXTRA_SNOOZED, true)
            }
            val pending = PendingIntent.getBroadcast(
                appContext,
                snoozeKey.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                if (canScheduleExact(appContext)) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                }
                AlarmStore.add(appContext, snoozeKey)
            } catch (_: SecurityException) {
                runCatching {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                    AlarmStore.add(appContext, snoozeKey)
                }
            }
        }

        fun scheduleMidnightRefresh(context: Context) {
            val appContext = context.applicationContext
            val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(appContext, SystemEventReceiver::class.java).apply {
                action = SystemEventReceiver.ACTION_MIDNIGHT
            }
            val pending = PendingIntent.getBroadcast(
                appContext,
                MIDNIGHT_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val zone = ZoneId.systemDefault()
            val next = ZonedDateTime.now(zone).toLocalDate().plusDays(1).atStartOfDay(zone).plusSeconds(5)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending)
                }
            } catch (_: SecurityException) {
                // The date-change broadcast and next app start still refresh the widgets.
            }
        }

        suspend fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            ReminderScheduler(appContext).syncAll()
            WidgetUpdater.updateAll(appContext)
        }
    }
}
