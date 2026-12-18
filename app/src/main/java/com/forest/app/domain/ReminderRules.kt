package com.forest.app.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

enum class LeadUnit {
    DAYS,
    HOURS
}

data class LeadTime(val unit: LeadUnit, val amount: Int) {
    val token: String
        get() = if (unit == LeadUnit.DAYS) "d$amount" else "h$amount"
}

data class ReminderSpec(
    val enabled: Boolean,
    val offsets: String,
    val reminderTime: String
)

data class Trigger(
    val lead: LeadTime,
    val at: ZonedDateTime
) {
    val token: String get() = lead.token
}

object ReminderRules {
    const val DEFAULT_OFFSETS = "d3,d1"
    const val DEFAULT_TIME = "09:00"

    private val leadOrder = compareBy<LeadTime>({ if (it.unit == LeadUnit.DAYS) 0 else 1 }, { -it.amount })

    fun decode(raw: String): List<LeadTime> {
        val result = LinkedHashSet<LeadTime>()
        raw.split(',').forEach { token ->
            val text = token.trim()
            if (text.length < 2) return@forEach
            val unit = when (text[0]) {
                'd' -> LeadUnit.DAYS
                'h' -> LeadUnit.HOURS
                else -> return@forEach
            }
            val amount = text.substring(1).toIntOrNull() ?: return@forEach
            if (amount < 0) return@forEach
            if (unit == LeadUnit.DAYS && (amount < 1 || amount > 365)) return@forEach
            if (unit == LeadUnit.HOURS && amount > 168) return@forEach
            result += LeadTime(unit, amount)
        }
        return result.sortedWith(leadOrder)
    }

    fun encode(values: Collection<LeadTime>): String =
        values.distinct().sortedWith(leadOrder).joinToString(",") { it.token }

    fun parseTime(raw: String): LocalTime =
        runCatching { LocalTime.parse(raw) }.getOrElse { LocalTime.of(9, 0) }

    fun formatTime(time: LocalTime): String = time.format(DateTimeFormatter.ofPattern("HH:mm"))

    fun isTimed(allDay: Boolean, time: LocalTime?): Boolean = !allDay && time != null

    /**
     * Builds the future notification times for one event, task or holiday occurrence.
     *
     * Day-based lead times always land on the chosen notification time.
     * Hour-based lead times count back from the start time for timed items,
     * or from the notification time on the same date for all-day items.
     */
    fun triggers(
        date: LocalDate,
        time: LocalTime?,
        allDay: Boolean,
        spec: ReminderSpec,
        zone: ZoneId,
        now: ZonedDateTime
    ): List<Trigger> {
        if (!spec.enabled) return emptyList()
        val reminderTime = parseTime(spec.reminderTime)
        val timed = isTimed(allDay, time)
        val anchor = if (timed) {
            date.atTime(time!!).atZone(zone)
        } else {
            date.atTime(reminderTime).atZone(zone)
        }
        return decode(spec.offsets).map { lead ->
            val at = when (lead.unit) {
                LeadUnit.DAYS -> date.minusDays(lead.amount.toLong()).atTime(reminderTime).atZone(zone)
                LeadUnit.HOURS -> anchor.minusHours(lead.amount.toLong())
            }
            Trigger(lead, at)
        }.filter { it.at.isAfter(now) }.sortedBy { it.at }
    }
}
