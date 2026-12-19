package com.forest.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.forest.app.MainActivity
import com.forest.app.R
import com.forest.app.data.LocaleHelper
import com.forest.app.domain.DeepLinks
import com.forest.app.domain.ForestDates
import com.forest.app.domain.ForestDeepLink
import com.forest.app.domain.HolidayKind
import com.forest.app.domain.LeadTime
import com.forest.app.domain.LeadUnit
import java.time.LocalDate
import java.time.LocalTime

enum class NotificationKind {
    EVENT,
    TASK,
    HOLIDAY
}

data class NotificationContent(
    val kind: NotificationKind,
    val title: String,
    val lead: LeadTime,
    val allDay: Boolean,
    val date: LocalDate,
    val time: LocalTime? = null,
    val holidayKind: HolidayKind? = null,
    val isTask: Boolean = false,
    val destination: ForestDeepLink
)

object NotificationHelper {
    const val CHANNEL_ID = "forest_reminders"
    const val ACTION_REMINDER = "com.forest.app.action.REMINDER"
    const val ACTION_NOTIFICATION_DONE = "com.forest.app.action.NOTIFICATION_DONE"
    const val ACTION_NOTIFICATION_SNOOZE = "com.forest.app.action.NOTIFICATION_SNOOZE"
    const val EXTRA_ALARM_KEY = "alarm_key"
    const val EXTRA_SNOOZE_MINUTES = "snooze_minutes"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val ctx = LocaleHelper.localized(context)
        val channel = NotificationChannel(
            CHANNEL_ID,
            ctx.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = ctx.getString(R.string.notification_channel_desc)
            enableVibration(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun areNotificationsEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun canPostNotifications(context: Context): Boolean {
        if (!areNotificationsEnabled(context)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun cancel(context: Context, alarmKey: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(alarmKey.hashCode()) }
    }

    fun buildNotification(context: Context, content: NotificationContent, alarmKey: String): android.app.Notification {
        val ctx = LocaleHelper.localized(context)
        val res = ctx.resources
        val locale = LocaleHelper.locale(context)

        val timePhrase = when {
            content.lead.unit == LeadUnit.HOURS && content.lead.amount == 0 -> when {
                content.allDay -> res.getString(R.string.notif_today)
                content.isTask -> res.getString(R.string.notif_due_now)
                else -> res.getString(R.string.notif_starts_now)
            }
            content.lead.unit == LeadUnit.DAYS -> {
                if (content.lead.amount == 1) res.getString(R.string.notif_tomorrow)
                else res.getQuantityString(R.plurals.notif_in_days, content.lead.amount, content.lead.amount)
            }
            else -> res.getQuantityString(R.plurals.notif_in_hours, content.lead.amount, content.lead.amount)
        }

        val kindLabel = when (content.kind) {
            NotificationKind.EVENT -> res.getString(R.string.notification_kind_event)
            NotificationKind.TASK -> res.getString(R.string.notification_kind_reminder)
            NotificationKind.HOLIDAY -> if (content.holidayKind == HolidayKind.COMMEMORATION) {
                res.getString(R.string.notification_kind_holiday_commemoration)
            } else {
                res.getString(R.string.notification_kind_holiday_day_off)
            }
        }

        val dateText = if (!content.allDay && content.time != null) {
            ForestDates.dateTime(content.date, content.time, locale)
        } else {
            ForestDates.fullDate(content.date, locale, includeYear = true, includeWeekday = true)
        }
        val body = listOf(timePhrase, kindLabel, dateText).joinToString(" · ")

        val tapIntent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            DeepLinks.writeTo(this, content.destination)
        }
        val tapPendingIntent = PendingIntent.getActivity(
            ctx,
            alarmKey.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_forest)
            .setContentTitle(content.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setColor(ContextCompat.getColor(ctx, R.color.forest_green))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(tapPendingIntent)

        if (content.kind == NotificationKind.TASK) {
            val doneIntent = Intent(ctx, ReminderReceiver::class.java).apply {
                action = ACTION_NOTIFICATION_DONE
                putExtra(EXTRA_ALARM_KEY, alarmKey)
            }
            val donePending = PendingIntent.getBroadcast(
                ctx,
                alarmKey.hashCode() * 31 + 1,
                doneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_check, res.getString(R.string.notif_action_done), donePending)
        }

        val snoozeOptions = listOf(
            Triple(R.string.notif_action_snooze_10, 10, 2),
            Triple(R.string.notif_action_snooze_1h, 60, 3),
            Triple(R.string.notif_action_snooze_morning, 0, 4)
        )
        snoozeOptions.forEach { (labelRes, minutes, slot) ->
            val snoozeIntent = Intent(ctx, ReminderReceiver::class.java).apply {
                action = ACTION_NOTIFICATION_SNOOZE
                putExtra(EXTRA_ALARM_KEY, alarmKey)
                putExtra(EXTRA_SNOOZE_MINUTES, minutes)
            }
            val snoozePending = PendingIntent.getBroadcast(
                ctx,
                alarmKey.hashCode() * 31 + slot,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(R.drawable.ic_snooze, res.getString(labelRes), snoozePending)
        }

        return builder.build()
    }

    fun notify(context: Context, alarmKey: String, content: NotificationContent) {
        if (!canPostNotifications(context)) return
        val notification = buildNotification(context, content, alarmKey)
        try {
            NotificationManagerCompat.from(context).notify(alarmKey.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission was removed between the check and the call.
        }
    }
}
