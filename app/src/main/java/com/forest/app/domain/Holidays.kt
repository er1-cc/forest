package com.forest.app.domain

import androidx.annotation.StringRes
import com.forest.app.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

enum class HolidayKind {
    PUBLIC,
    COMMEMORATION
}

sealed interface HolidayRule {
    data class Fixed(val month: Int, val day: Int) : HolidayRule
    data class EasterOffset(val days: Int) : HolidayRule
    data class NthWeekday(val month: Int, val dayOfWeek: DayOfWeek, val ordinal: Int) : HolidayRule
}

data class HolidayDef(
    val id: String,
    val kind: HolidayKind,
    @StringRes val nameRes: Int,
    val rule: HolidayRule
)

data class HolidayOccurrence(
    val holiday: HolidayDef,
    val date: LocalDate
)

/**
 * Built-in Lithuanian days.
 *
 * Public holidays follow the Labour Code, Article 123 (16 non-working days each year).
 * Commemorative days are a selected national set from the Law on Commemorative Days.
 */
object Holidays {

    val all: List<HolidayDef> = listOf(
        // Public holidays: 12 fixed dates + Easter Sunday/Monday + Mother's/Father's Day.
        HolidayDef("new_year", HolidayKind.PUBLIC, R.string.holiday_new_year, HolidayRule.Fixed(1, 1)),
        HolidayDef("state_restoration", HolidayKind.PUBLIC, R.string.holiday_state_restoration, HolidayRule.Fixed(2, 16)),
        HolidayDef("independence_restoration", HolidayKind.PUBLIC, R.string.holiday_independence_restoration, HolidayRule.Fixed(3, 11)),
        HolidayDef("easter_sunday", HolidayKind.PUBLIC, R.string.holiday_easter_sunday, HolidayRule.EasterOffset(0)),
        HolidayDef("easter_monday", HolidayKind.PUBLIC, R.string.holiday_easter_monday, HolidayRule.EasterOffset(1)),
        HolidayDef("labour_day", HolidayKind.PUBLIC, R.string.holiday_labour_day, HolidayRule.Fixed(5, 1)),
        HolidayDef("mothers_day", HolidayKind.PUBLIC, R.string.holiday_mothers_day, HolidayRule.NthWeekday(5, DayOfWeek.SUNDAY, 1)),
        HolidayDef("fathers_day", HolidayKind.PUBLIC, R.string.holiday_fathers_day, HolidayRule.NthWeekday(6, DayOfWeek.SUNDAY, 1)),
        HolidayDef("midsummer", HolidayKind.PUBLIC, R.string.holiday_midsummer, HolidayRule.Fixed(6, 24)),
        HolidayDef("statehood", HolidayKind.PUBLIC, R.string.holiday_statehood, HolidayRule.Fixed(7, 6)),
        HolidayDef("assumption", HolidayKind.PUBLIC, R.string.holiday_assumption, HolidayRule.Fixed(8, 15)),
        HolidayDef("all_saints", HolidayKind.PUBLIC, R.string.holiday_all_saints, HolidayRule.Fixed(11, 1)),
        HolidayDef("all_souls", HolidayKind.PUBLIC, R.string.holiday_all_souls, HolidayRule.Fixed(11, 2)),
        HolidayDef("christmas_eve", HolidayKind.PUBLIC, R.string.holiday_christmas_eve, HolidayRule.Fixed(12, 24)),
        HolidayDef("christmas_day", HolidayKind.PUBLIC, R.string.holiday_christmas_day, HolidayRule.Fixed(12, 25)),
        HolidayDef("christmas_second", HolidayKind.PUBLIC, R.string.holiday_christmas_second, HolidayRule.Fixed(12, 26)),

        // Selected national commemorative days.
        HolidayDef("defenders", HolidayKind.COMMEMORATION, R.string.holiday_defenders, HolidayRule.Fixed(1, 13)),
        HolidayDef("energy_independence", HolidayKind.COMMEMORATION, R.string.holiday_energy_independence, HolidayRule.Fixed(2, 9)),
        HolidayDef("st_casimir", HolidayKind.COMMEMORATION, R.string.holiday_st_casimir, HolidayRule.Fixed(3, 4)),
        HolidayDef("civil_resistance", HolidayKind.COMMEMORATION, R.string.holiday_civil_resistance, HolidayRule.Fixed(5, 14)),
        HolidayDef("mourning_hope", HolidayKind.COMMEMORATION, R.string.holiday_mourning_hope, HolidayRule.Fixed(6, 14)),
        HolidayDef("occupation_genocide", HolidayKind.COMMEMORATION, R.string.holiday_occupation_genocide, HolidayRule.Fixed(6, 15)),
        HolidayDef("zalgiris", HolidayKind.COMMEMORATION, R.string.holiday_zalgiris, HolidayRule.Fixed(7, 15)),
        HolidayDef("baltic_way", HolidayKind.COMMEMORATION, R.string.holiday_baltic_way, HolidayRule.Fixed(8, 23)),
        HolidayDef("freedom", HolidayKind.COMMEMORATION, R.string.holiday_freedom, HolidayRule.Fixed(8, 31)),
        HolidayDef("knowledge", HolidayKind.COMMEMORATION, R.string.holiday_knowledge, HolidayRule.Fixed(9, 1)),
        HolidayDef("jewish_genocide_remembrance", HolidayKind.COMMEMORATION, R.string.holiday_jewish_genocide_remembrance, HolidayRule.Fixed(9, 23)),
        HolidayDef("armed_forces", HolidayKind.COMMEMORATION, R.string.holiday_armed_forces, HolidayRule.Fixed(11, 23))
    )

    fun byId(id: String): HolidayDef? = all.firstOrNull { it.id == id }

    /** Gregorian Easter Sunday using the anonymous computus algorithm. */
    fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    fun dateFor(def: HolidayDef, year: Int): LocalDate = when (val rule = def.rule) {
        is HolidayRule.Fixed -> LocalDate.of(year, rule.month, rule.day)
        is HolidayRule.EasterOffset -> easterSunday(year).plusDays(rule.days.toLong())
        is HolidayRule.NthWeekday -> LocalDate.of(year, rule.month, 1)
            .with(TemporalAdjusters.dayOfWeekInMonth(rule.ordinal, rule.dayOfWeek))
    }

    fun occurrences(year: Int): List<HolidayOccurrence> =
        all.map { HolidayOccurrence(it, dateFor(it, year)) }
            .sortedWith(compareBy<HolidayOccurrence> { it.date }.thenBy { it.holiday.kind.ordinal }.thenBy { it.holiday.id })

    fun occurrences(start: LocalDate, endInclusive: LocalDate): List<HolidayOccurrence> {
        if (endInclusive.isBefore(start)) return emptyList()
        return (start.year..endInclusive.year)
            .flatMap { occurrences(it) }
            .filter { !it.date.isBefore(start) && !it.date.isAfter(endInclusive) }
            .sortedWith(compareBy<HolidayOccurrence> { it.date }.thenBy { it.holiday.kind.ordinal }.thenBy { it.holiday.id })
    }

    fun onDate(date: LocalDate): List<HolidayOccurrence> =
        occurrences(date.year).filter { it.date == date }

    fun publicCount(year: Int): Int = occurrences(year).count { it.holiday.kind == HolidayKind.PUBLIC }

    /** The next occurrence of a recurring holiday, searching this year and future years. */
    fun nextOccurrence(id: String, from: LocalDate, maxYearsAhead: Int = 8): HolidayOccurrence? {
        val def = byId(id) ?: return null
        for (year in from.year..(from.year + maxYearsAhead)) {
            val date = dateFor(def, year)
            if (!date.isBefore(from)) return HolidayOccurrence(def, date)
        }
        return null
    }
}
