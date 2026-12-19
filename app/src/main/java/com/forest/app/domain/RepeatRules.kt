package com.forest.app.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Repeat rules: once, every day, every weekday, every week, every 2 weeks, every month,
 * every 3 months, every year, plus custom intervals and selected weekdays.
 */
object RepeatRules {
    const val NONE = "none"
    const val DAILY = "daily"
    const val WEEKDAYS = "weekdays"
    const val WEEKLY = "weekly"
    const val BIWEEKLY = "biweekly"
    const val MONTHLY = "monthly"
    const val QUARTERLY = "quarterly"
    const val YEARLY = "yearly"

    const val PREFIX_DAYS = "every_days:"
    const val PREFIX_WEEKS = "every_weeks:"
    const val PREFIX_MONTHS = "every_months:"
    const val PREFIX_WEEKDAYS = "on_weekdays:"

    val all: List<String> = listOf(NONE, DAILY, WEEKDAYS, WEEKLY, BIWEEKLY, MONTHLY, QUARTERLY, YEARLY)

    fun everyDays(days: Int): String = "$PREFIX_DAYS${days.coerceIn(1, 365)}"

    fun everyWeeks(weeks: Int): String = "$PREFIX_WEEKS${weeks.coerceIn(1, 52)}"

    fun everyMonths(months: Int): String = "$PREFIX_MONTHS${months.coerceIn(1, 24)}"

    /** ISO weekday numbers: 1 = Monday ... 7 = Sunday. */
    fun onWeekdays(days: Collection<Int>): String {
        val clean = days.filter { it in 1..7 }.distinct().sorted()
        if (clean.isEmpty()) return NONE
        if (clean == (1..5).toList()) return WEEKDAYS
        if (clean.size == 7) return DAILY
        return "$PREFIX_WEEKDAYS${clean.joinToString(",")}"
    }

    fun selectedWeekdays(raw: String?): Set<Int> {
        val clean = normalize(raw)
        if (clean == WEEKDAYS) return (1..5).toSet()
        if (clean == DAILY) return (1..7).toSet()
        if (!clean.startsWith(PREFIX_WEEKDAYS)) return emptySet()
        return clean.removePrefix(PREFIX_WEEKDAYS)
            .split(',')
            .mapNotNull { it.toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()
    }

    fun customValue(raw: String?): Int? {
        val clean = normalize(raw)
        val prefix = listOf(PREFIX_DAYS, PREFIX_WEEKS, PREFIX_MONTHS).firstOrNull { clean.startsWith(it) } ?: return null
        return clean.removePrefix(prefix).toIntOrNull()
    }

    fun normalize(raw: String?): String {
        val value = raw?.trim()?.lowercase().orEmpty()
        if (value in all) return value
        if (value.startsWith(PREFIX_DAYS)) {
            val n = value.removePrefix(PREFIX_DAYS).toIntOrNull() ?: return NONE
            return if (n in 1..365) everyDays(n) else NONE
        }
        if (value.startsWith(PREFIX_WEEKS)) {
            val n = value.removePrefix(PREFIX_WEEKS).toIntOrNull() ?: return NONE
            return if (n in 1..52) everyWeeks(n) else NONE
        }
        if (value.startsWith(PREFIX_MONTHS)) {
            val n = value.removePrefix(PREFIX_MONTHS).toIntOrNull() ?: return NONE
            return if (n in 1..24) everyMonths(n) else NONE
        }
        if (value.startsWith(PREFIX_WEEKDAYS)) {
            val parts = value.removePrefix(PREFIX_WEEKDAYS).split(',')
            val days = parts.map { it.trim().toIntOrNull() ?: return NONE }
            if (days.isEmpty() || days.any { it !in 1..7 }) return NONE
            return onWeekdays(days)
        }
        return NONE
    }

    fun isRepeating(raw: String?): Boolean = normalize(raw) != NONE

    fun isCustom(raw: String?): Boolean {
        val clean = normalize(raw)
        return clean != NONE && clean !in all
    }

    private fun clamped(year: Int, month: Int, day: Int): LocalDate {
        val length = YearMonth.of(year, month).lengthOfMonth()
        return LocalDate.of(year, month, day.coerceAtMost(length))
    }

    /**
     * Occurrence start dates for an item that starts on [start] and repeats by [rule].
     * Only dates between [from] and [to] are returned, in ascending order.
     */
    fun occurrenceStarts(
        start: LocalDate,
        rule: String,
        from: LocalDate,
        to: LocalDate,
        limit: Int = 500
    ): List<LocalDate> {
        val clean = normalize(rule)
        if (to.isBefore(from) || to.isBefore(start)) return emptyList()
        val lower = if (from.isBefore(start)) start else from
        val result = ArrayList<LocalDate>()

        fun addIfInRange(date: LocalDate): Boolean {
            if (date.isAfter(to)) return false
            if (!date.isBefore(lower) && result.size < limit) result += date
            return result.size < limit
        }

        fun addByDayStep(step: Long) {
            val diff = ChronoUnit.DAYS.between(start, lower)
            val jumps = if (diff <= 0) 0L else (diff + step - 1L) / step
            var date = start.plusDays(jumps * step)
            while (!date.isAfter(to) && result.size < limit) {
                addIfInRange(date)
                date = date.plusDays(step)
            }
        }

        fun addByMonthStep(stepMonths: Long) {
            var index = 0L
            while (index < 10000L && result.size < limit) {
                val month = YearMonth.from(start).plusMonths(index * stepMonths)
                val date = clamped(month.year, month.monthValue, start.dayOfMonth)
                if (date.isAfter(to)) break
                addIfInRange(date)
                index++
            }
        }

        when (clean) {
            NONE -> if (!start.isBefore(from) && !start.isAfter(to)) result += start
            DAILY -> addByDayStep(1L)
            WEEKLY -> addByDayStep(7L)
            BIWEEKLY -> addByDayStep(14L)
            WEEKDAYS -> {
                var date = lower
                while (date.dayOfWeek.value >= 6) date = date.plusDays(1)
                while (!date.isAfter(to) && result.size < limit) {
                    if (!addIfInRange(date)) break
                    date = date.plusDays(1)
                    while (date.dayOfWeek.value >= 6) date = date.plusDays(1)
                }
            }
            MONTHLY -> addByMonthStep(1L)
            QUARTERLY -> addByMonthStep(3L)
            YEARLY -> {
                var year = start.year
                while (result.size < limit) {
                    val date = clamped(year, start.monthValue, start.dayOfMonth)
                    if (date.isAfter(to)) break
                    if (!date.isBefore(start)) addIfInRange(date)
                    year++
                }
            }
            else -> when {
                clean.startsWith(PREFIX_DAYS) -> {
                    val step = clean.removePrefix(PREFIX_DAYS).toLongOrNull() ?: 1L
                    addByDayStep(step)
                }
                clean.startsWith(PREFIX_WEEKS) -> {
                    val step = (clean.removePrefix(PREFIX_WEEKS).toLongOrNull() ?: 1L) * 7L
                    addByDayStep(step)
                }
                clean.startsWith(PREFIX_MONTHS) -> {
                    val step = clean.removePrefix(PREFIX_MONTHS).toLongOrNull() ?: 1L
                    addByMonthStep(step)
                }
                clean.startsWith(PREFIX_WEEKDAYS) -> {
                    val days = selectedWeekdays(clean)
                    var date = lower
                    while (!date.isAfter(to) && result.size < limit) {
                        if (date.dayOfWeek.value in days) {
                            if (!addIfInRange(date)) break
                        }
                        date = date.plusDays(1)
                    }
                }
            }
        }
        return result
    }

    fun occursOn(start: LocalDate, rule: String, date: LocalDate): Boolean =
        occurrenceStarts(start, rule, date, date, limit = 1).isNotEmpty()

    /** First occurrence on or after [from]. For a non-repeating item this is [start]. */
    fun nextOnOrAfter(start: LocalDate, rule: String, from: LocalDate): LocalDate {
        if (normalize(rule) == NONE) return start
        val target = if (from.isBefore(start)) start else from
        return occurrenceStarts(start, rule, target, LocalDate.of(9999, 12, 31), limit = 1)
            .firstOrNull() ?: start
    }

    fun nextAfter(start: LocalDate, rule: String, after: LocalDate): LocalDate =
        nextOnOrAfter(start, rule, after.plusDays(1))

    /**
     * If [day] falls inside an occurrence that starts on [start] and ends on [endDate],
     * returns the start date of that occurrence. Otherwise returns null.
     */
    fun occurrenceStartForDay(
        start: LocalDate,
        rule: String,
        endDate: LocalDate?,
        day: LocalDate
    ): LocalDate? {
        val duration = if (endDate != null && endDate.isAfter(start)) {
            ChronoUnit.DAYS.between(start, endDate)
        } else 0L
        val firstAllowed = day.minusDays(duration)
        val starts = occurrenceStarts(start, rule, firstAllowed, day, limit = (duration + 2).toInt().coerceAtLeast(2))
        if (starts.isEmpty()) return null
        return starts.firstOrNull { it == day } ?: starts.lastOrNull()
    }

    fun spansOn(start: LocalDate, rule: String, endDate: LocalDate?, day: LocalDate): Boolean =
        occurrenceStartForDay(start, rule, endDate, day) != null

    /**
     * Next due date after a repeating task is completed.
     * It always moves past both the old due date and today.
     */
    fun advanceTaskDate(due: LocalDate, rule: String, today: LocalDate): LocalDate {
        val clean = normalize(rule)
        if (clean == NONE) return due
        val base = if (due.isAfter(today)) due else today
        return nextAfter(due, clean, base)
    }
}
