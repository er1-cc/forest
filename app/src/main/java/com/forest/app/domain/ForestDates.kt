package com.forest.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Date formatting that matches each app language. */
object ForestDates {
    fun isLithuanian(locale: Locale): Boolean = locale.language.equals("lt", ignoreCase = true)

    private fun pattern(format: String, locale: Locale): DateTimeFormatter =
        DateTimeFormatter.ofPattern(format, locale)

    fun monthYear(month: YearMonth, locale: Locale): String =
        if (isLithuanian(locale)) {
            pattern("y 'm.' LLLL", locale).format(month)
        } else {
            pattern("LLLL y", locale).format(month)
        }

    fun weekdayNarrow(day: DayOfWeek, locale: Locale): String =
        day.getDisplayName(TextStyle.NARROW, locale)

    /** Days of the week in display order, starting on Sunday or Monday. */
    fun weekDays(sundayFirst: Boolean): List<DayOfWeek> =
        if (sundayFirst) {
            listOf(
                DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY
            )
        } else {
            DayOfWeek.values().toList()
        }

    /** Column offset (0..6) of a weekday in a week that starts on Sunday or Monday. */
    fun weekStartOffset(day: DayOfWeek, sundayFirst: Boolean): Int =
        if (sundayFirst) day.value % 7 else day.value - 1

    /** First day of the calendar grid that shows the month containing [dayInMonth]. */
    fun monthGridStart(dayInMonth: LocalDate, sundayFirst: Boolean): LocalDate =
        dayInMonth.minusDays(weekStartOffset(dayInMonth.dayOfWeek, sundayFirst).toLong())

    /** Example: "Ketvirtadienis, gruodžio 17 d." or "Thursday, 17 December". */
    fun weekdayDate(date: LocalDate, locale: Locale): String {
        val raw = if (isLithuanian(locale)) {
            pattern("EEEE, MMMM d 'd.'", locale).format(date)
        } else {
            pattern("EEEE, d MMMM", locale).format(date)
        }
        return capitalize(raw, locale)
    }

    /** Example with year: "2026 m. gruodžio 17 d., ketvirtadienis" or "Thursday, 17 December 2026". */
    fun fullDate(date: LocalDate, locale: Locale, includeYear: Boolean = true, includeWeekday: Boolean = true): String {
        val result = when {
            isLithuanian(locale) && includeYear && includeWeekday -> pattern("y 'm.' MMMM d 'd.', EEEE", locale).format(date)
            isLithuanian(locale) && includeYear -> pattern("y 'm.' MMMM d 'd.'", locale).format(date)
            isLithuanian(locale) && includeWeekday -> pattern("EEEE, MMMM d 'd.'", locale).format(date)
            isLithuanian(locale) -> pattern("MMMM d 'd.'", locale).format(date)
            includeYear && includeWeekday -> pattern("EEEE, d MMMM y", locale).format(date)
            includeYear -> pattern("d MMMM y", locale).format(date)
            includeWeekday -> pattern("EEEE, d MMMM", locale).format(date)
            else -> pattern("d MMMM", locale).format(date)
        }
        return capitalize(result, locale)
    }

    fun shortDate(date: LocalDate, locale: Locale, includeYear: Boolean = false): String =
        when {
            isLithuanian(locale) && includeYear -> pattern("y 'm.' MMMM d 'd.'", locale).format(date)
            isLithuanian(locale) -> pattern("MMMM d 'd.'", locale).format(date)
            includeYear -> pattern("d MMM y", locale).format(date)
            else -> pattern("d MMM", locale).format(date)
        }

    fun dateTime(date: LocalDate, time: LocalTime, locale: Locale): String =
        fullDate(date, locale, includeYear = true) + " · " + ReminderRules.formatTime(time)

    fun capitalize(text: String, locale: Locale): String =
        text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}
