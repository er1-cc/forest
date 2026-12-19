package com.forest.app.domain

import com.forest.app.data.EventEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Reads and writes basic iCalendar (.ics) files for moving events between apps. */
object IcsCodec {
    private val dateFmt = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val dateTimeFmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val timeFmt = DateTimeFormatter.ofPattern("HHmmss")
    private val weekdayCodes = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
    private val weekdayToIso = mapOf(
        "MO" to 1, "TU" to 2, "WE" to 3, "TH" to 4, "FR" to 5, "SA" to 6, "SU" to 7
    )

    fun encode(events: List<EventEntity>): String {
        val out = StringBuilder()
        fun line(value: String) {
            // Fold long lines at 75 characters, as the iCalendar format requires.
            var rest = value
            var first = true
            while (rest.length > 75) {
                val cut = if (first) 75 else 74
                out.append(rest.take(cut)).append("\r\n ")
                rest = rest.drop(cut)
                first = false
            }
            out.append(rest).append("\r\n")
        }
        line("BEGIN:VCALENDAR")
        line("VERSION:2.0")
        line("PRODID:-//Forest//Forest Calendar//EN")
        line("CALSCALE:GREGORIAN")
        events.forEach { event ->
            line("BEGIN:VEVENT")
            line("UID:forest-${event.id}-${event.startDate}@forest.app")
            line("DTSTAMP:${LocalDateTime.now().format(dateTimeFmt)}")
            val start = event.start()
            val endDate = event.end()
            if (event.allDay) {
                line("DTSTART;VALUE=DATE:${start.format(dateFmt)}")
                // DTEND is exclusive for all-day events.
                line("DTEND;VALUE=DATE:${endDate.plusDays(1).format(dateFmt)}")
            } else {
                val startTime = event.startLocalTime() ?: LocalTime.of(9, 0)
                line("DTSTART:${LocalDateTime.of(start, startTime).format(dateTimeFmt)}")
                val endTime = event.endLocalTime() ?: startTime.plusHours(1)
                val endDay = if (endTime.isBefore(startTime) && endDate == start) start.plusDays(1) else endDate
                line("DTEND:${LocalDateTime.of(endDay, endTime).format(dateTimeFmt)}")
            }
            line("SUMMARY:${escape(event.title)}")
            if (event.note.isNotBlank()) line("DESCRIPTION:${escape(event.note)}")
            val rrule = toRrule(event.repeatRule, start)
            if (rrule != null) line("RRULE:$rrule")
            line("END:VEVENT")
        }
        line("END:VCALENDAR")
        return out.toString()
    }

    /** Throws IllegalArgumentException when the text is not a usable calendar. */
    fun decode(raw: String): List<EventEntity> {
        val text = raw.replace("\r\n", "\n").replace('\r', '\n')
        val unfolded = text.replace(Regex("\n[ \t]"), "")
        val lines = unfolded.split('\n')
        if (lines.none { it.trim().equals("BEGIN:VCALENDAR", ignoreCase = true) } &&
            lines.none { it.trim().equals("BEGIN:VEVENT", ignoreCase = true) }
        ) {
            throw IllegalArgumentException("Not an iCalendar file")
        }
        val now = System.currentTimeMillis()
        val result = mutableListOf<EventEntity>()
        var inEvent = false
        var summary = ""
        var description = ""
        var dtStart: String? = null
        var dtEnd: String? = null
        var rrule: String? = null

        fun flush() {
            val startRaw = dtStart ?: return
            val startDateOnly = startRaw.length == 8
            val startDate = parseDate(startRaw) ?: return
            val startTime = if (startDateOnly) null else parseTime(startRaw)
            var endDate: String? = null
            var endTime: String? = null
            val endRaw = dtEnd
            if (endRaw != null) {
                val endDateParsed = parseDate(endRaw)
                if (endDateParsed != null) {
                    if (startDateOnly) {
                        val inclusive = endDateParsed.minusDays(1)
                        if (inclusive.isAfter(startDate)) endDate = inclusive.toString()
                    } else {
                        val endLocalTime = parseTime(endRaw)
                        endTime = endLocalTime?.toString()
                        if (endDateParsed.isAfter(startDate)) endDate = endDateParsed.minusDays(0).toString()
                        else if (endLocalTime != null && startTime != null && endLocalTime.isBefore(startTime)) {
                            endDate = startDate.plusDays(1).toString()
                        }
                    }
                }
            }
            result += EventEntity(
                id = 0L,
                title = summary.trim().ifEmpty { "Untitled event" },
                note = description.trim(),
                allDay = startDateOnly,
                startDate = startDate.toString(),
                startTime = startTime?.toString(),
                endDate = endDate,
                endTime = if (startDateOnly) null else endTime,
                repeatRule = fromRrule(rrule, startDate),
                notifyEnabled = false,
                offsets = ReminderRules.DEFAULT_OFFSETS,
                reminderTime = ReminderRules.DEFAULT_TIME,
                createdAt = now,
                updatedAt = now
            )
        }

        lines.forEach { rawLine ->
            val line = rawLine.trim()
            val colon = line.indexOf(':')
            val head = if (colon >= 0) line.substring(0, colon) else line
            val value = if (colon >= 0) line.substring(colon + 1) else ""
            val name = head.substringBefore(';').uppercase()
            when {
                name == "BEGIN" && value.equals("VEVENT", ignoreCase = true) -> {
                    inEvent = true
                    summary = ""
                    description = ""
                    dtStart = null
                    dtEnd = null
                    rrule = null
                }
                name == "END" && value.equals("VEVENT", ignoreCase = true) -> {
                    if (inEvent) flush()
                    inEvent = false
                }
                inEvent -> when (name) {
                    "SUMMARY" -> summary = unescape(value)
                    "DESCRIPTION" -> description = unescape(value)
                    "DTSTART" -> dtStart = value.trim()
                    "DTEND" -> dtEnd = value.trim()
                    "RRULE" -> rrule = value.trim()
                }
            }
        }
        return result
    }

    private fun escape(text: String): String = text
        .replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace(";", "\\;")
        .replace(",", "\\,")

    private fun unescape(text: String): String = text
        .replace("\\n", "\n")
        .replace("\\N", "\n")
        .replace("\\,", ",")
        .replace("\\;", ";")
        .replace("\\\\", "\\")

    private fun parseDate(value: String): LocalDate? {
        val clean = value.trim().substringBefore('T')
        return runCatching { LocalDate.parse(clean, dateFmt) }.getOrNull()
    }

    private fun parseTime(value: String): LocalTime? {
        val clean = value.trim().trimEnd('Z')
        if (!clean.contains('T')) return null
        val timePart = clean.substringAfter('T')
        return runCatching { LocalTime.parse(timePart.take(6), timeFmt) }.getOrNull()
    }

    private fun toRrule(rule: String, start: LocalDate): String? {
        val clean = RepeatRules.normalize(rule)
        if (clean == RepeatRules.NONE) return null
        return when {
            clean == RepeatRules.DAILY -> "FREQ=DAILY"
            clean == RepeatRules.WEEKDAYS -> "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR"
            clean == RepeatRules.WEEKLY -> "FREQ=WEEKLY"
            clean == RepeatRules.BIWEEKLY -> "FREQ=WEEKLY;INTERVAL=2"
            clean == RepeatRules.MONTHLY -> "FREQ=MONTHLY"
            clean == RepeatRules.QUARTERLY -> "FREQ=MONTHLY;INTERVAL=3"
            clean == RepeatRules.YEARLY -> "FREQ=YEARLY"
            clean.startsWith(RepeatRules.PREFIX_DAYS) -> {
                val n = RepeatRules.customValue(clean) ?: 1
                if (n == 1) "FREQ=DAILY" else "FREQ=DAILY;INTERVAL=$n"
            }
            clean.startsWith(RepeatRules.PREFIX_WEEKS) -> {
                val n = RepeatRules.customValue(clean) ?: 1
                if (n == 1) "FREQ=WEEKLY" else "FREQ=WEEKLY;INTERVAL=$n"
            }
            clean.startsWith(RepeatRules.PREFIX_MONTHS) -> {
                val n = RepeatRules.customValue(clean) ?: 1
                if (n == 1) "FREQ=MONTHLY" else "FREQ=MONTHLY;INTERVAL=$n"
            }
            clean.startsWith(RepeatRules.PREFIX_WEEKDAYS) -> {
                val days = RepeatRules.selectedWeekdays(clean).sorted()
                val codes = days.mapNotNull { weekdayCodes.getOrNull(it - 1) }
                if (codes.isEmpty()) "FREQ=DAILY" else "FREQ=WEEKLY;BYDAY=${codes.joinToString(",")}"
            }
            else -> null
        }
    }

    private fun fromRrule(rrule: String?, start: LocalDate): String {
        if (rrule.isNullOrBlank()) return RepeatRules.NONE
        val parts = rrule.split(';').associate { part ->
            val kv = part.split('=', limit = 2)
            kv.first().trim().uppercase() to (kv.getOrNull(1)?.trim()?.uppercase() ?: "")
        }
        val freq = parts["FREQ"] ?: return RepeatRules.NONE
        val interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val byDay = parts["BYDAY"]?.split(',')?.mapNotNull { code ->
            weekdayToIso[code.takeLast(2).uppercase()]
        }?.distinct()?.sorted().orEmpty()
        return when (freq) {
            "DAILY" -> if (interval == 1) RepeatRules.DAILY else RepeatRules.everyDays(interval)
            "WEEKLY" -> if (byDay.isEmpty()) {
                if (interval == 1) RepeatRules.WEEKLY else RepeatRules.everyWeeks(interval)
            } else if (byDay == listOf(1, 2, 3, 4, 5)) {
                if (interval == 1) RepeatRules.WEEKDAYS else RepeatRules.onWeekdays(byDay)
            } else {
                RepeatRules.onWeekdays(byDay)
            }
            "MONTHLY" -> if (interval == 1) RepeatRules.MONTHLY else RepeatRules.everyMonths(interval)
            "YEARLY" -> RepeatRules.YEARLY
            else -> RepeatRules.NONE
        }
    }
}
