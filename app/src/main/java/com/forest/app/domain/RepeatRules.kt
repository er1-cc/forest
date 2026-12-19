package com.forest.app.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Repeat rules: once, every day, every weekday, every week, every 2 weeks, every month, every 3 months, every year. */
object RepeatRules {
    const val NONE = "none"
    const val DAILY = "daily"
    const val WEEKDAYS = "weekdays"
    const val WEEKLY = "weekly"
    const val BIWEEKLY = "biweekly"
    const val MONTHLY = "monthly"
    const val QUARTERLY = "quarterly"
    const val YEARLY = "yearly"

    val all: List<String> = listOf(NONE, DAILY, WEEKDAYS, WEEKLY, BIWEEKLY, MONTHLY, QUARTERLY, YEARLY)

    fun normalize(raw: String?): String {
        val value = raw?.trim()?.lowercase().orEmpty()
        return if (value in all) value else NONE
    }

    fun isRepeating(raw: String?): Boolean = normalize(raw) != NONE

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

        when (clean) {
            NONE -> if (!start.isBefore(from) && !start.isAfter(to)) result += start
            DAILY, WEEKLY, BIWEEKLY -> {
                val step = when (clean) {
                    DAILY -> 1L
                    WEEKLY -> 7L
                    else -> 14L
                }
                val diff = ChronoUnit.DAYS.between(start, lower)
                val jumps = if (diff <= 0) 0L else (diff + step - 1L) / step
                var date = start.plusDays(jumps * step)
                while (!date.isAfter(to) && result.size < limit) {
                    addIfInRange(date)
                    date = date.plusDays(step)
                }
            }
            WEEKDAYS -> {
                var date = lower
                while (date.dayOfWeek.value >= 6) date = date.plusDays(1)
                while (!date.isAfter(to) && result.size < limit) {
                    if (!addIfInRange(date)) break
                    date = date.plusDays(1)
                    while (date.dayOfWeek.value >= 6) date = date.plusDays(1)
                }
            }
            MONTHLY, QUARTERLY -> {
                val stepMonths = if (clean == MONTHLY) 1L else 3L
                var index = 0L
                while (index < 10000L && result.size < limit) {
                    val month = YearMonth.from(start).plusMonths(index * stepMonths)
                    val date = clamped(month.year, month.monthValue, start.dayOfMonth)
                    if (date.isAfter(to)) break
                    addIfInRange(date)
                    index++
                }
            }
            YEARLY -> {
                var year = start.year
                while (result.size < limit) {
                    val date = clamped(year, start.monthValue, start.dayOfMonth)
                    if (date.isAfter(to)) break
                    if (!date.isBefore(start)) addIfInRange(date)
                    year++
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
