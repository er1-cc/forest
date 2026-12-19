package com.forest.app

import com.forest.app.domain.RepeatRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RepeatRulesTest {

    @Test
    fun weekdaysSkipSaturdayAndSunday() {
        val start = LocalDate.of(2026, 6, 5) // Friday
        val dates = RepeatRules.occurrenceStarts(
            start = start,
            rule = RepeatRules.WEEKDAYS,
            from = start,
            to = LocalDate.of(2026, 6, 16)
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 6, 5),
                LocalDate.of(2026, 6, 8),
                LocalDate.of(2026, 6, 9),
                LocalDate.of(2026, 6, 10),
                LocalDate.of(2026, 6, 11),
                LocalDate.of(2026, 6, 12),
                LocalDate.of(2026, 6, 15),
                LocalDate.of(2026, 6, 16)
            ),
            dates
        )
        assertFalse(RepeatRules.occursOn(start, RepeatRules.WEEKDAYS, LocalDate.of(2026, 6, 6)))
        assertTrue(RepeatRules.occursOn(start, RepeatRules.WEEKDAYS, LocalDate.of(2026, 6, 8)))
    }

    @Test
    fun weekdayRepeatStartingOnWeekendBeginsOnMonday() {
        val start = LocalDate.of(2026, 6, 6) // Saturday
        val next = RepeatRules.nextOnOrAfter(start, RepeatRules.WEEKDAYS, start)
        assertEquals(LocalDate.of(2026, 6, 8), next)
        assertFalse(RepeatRules.occursOn(start, RepeatRules.WEEKDAYS, start))
    }

    @Test
    fun biweeklyKeepsFourteenDayStep() {
        val start = LocalDate.of(2026, 1, 5)
        val dates = RepeatRules.occurrenceStarts(
            start = start,
            rule = RepeatRules.BIWEEKLY,
            from = LocalDate.of(2026, 1, 1),
            to = LocalDate.of(2026, 2, 15)
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 5),
                LocalDate.of(2026, 1, 19),
                LocalDate.of(2026, 2, 2)
            ),
            dates
        )
    }

    @Test
    fun quarterlyClampsMonthEndAndStepsThreeMonths() {
        val start = LocalDate.of(2026, 1, 31)
        val dates = RepeatRules.occurrenceStarts(
            start = start,
            rule = RepeatRules.QUARTERLY,
            from = start,
            to = LocalDate.of(2026, 8, 31)
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 4, 30),
                LocalDate.of(2026, 7, 31)
            ),
            dates
        )
    }

    @Test
    fun oldRulesStillWork() {
        val start = LocalDate.of(2026, 3, 10)
        assertEquals(
            listOf(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 11)),
            RepeatRules.occurrenceStarts(start, RepeatRules.DAILY, start, LocalDate.of(2026, 3, 11))
        )
        assertEquals(
            listOf(LocalDate.of(2026, 3, 10), LocalDate.of(2027, 3, 10)),
            RepeatRules.occurrenceStarts(start, RepeatRules.YEARLY, start, LocalDate.of(2027, 3, 10))
        )
        assertEquals(RepeatRules.NONE, RepeatRules.normalize("unknown"))
    }

    @Test
    fun customEveryDaysAndWeeksAndMonthsWork() {
        val start = LocalDate.of(2026, 1, 31)
        assertEquals(
            listOf(start, LocalDate.of(2026, 2, 3), LocalDate.of(2026, 2, 6)),
            RepeatRules.occurrenceStarts(start, RepeatRules.everyDays(3), start, LocalDate.of(2026, 2, 6))
        )
        assertEquals(
            listOf(start, LocalDate.of(2026, 2, 14)),
            RepeatRules.occurrenceStarts(start, RepeatRules.everyWeeks(2), start, LocalDate.of(2026, 2, 20))
        )
        assertEquals(
            listOf(start, LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)),
            RepeatRules.occurrenceStarts(start, RepeatRules.everyMonths(1), start, LocalDate.of(2026, 3, 31))
        )
        assertEquals("every_days:5", RepeatRules.normalize(" EVERY_DAYS:5 "))
        assertTrue(RepeatRules.isCustom(RepeatRules.everyWeeks(3)))
        assertFalse(RepeatRules.isCustom(RepeatRules.WEEKLY))
    }

    @Test
    fun selectedWeekdaysRepeatOnThoseDaysOnly() {
        val start = LocalDate.of(2026, 6, 1) // Monday
        val rule = RepeatRules.onWeekdays(listOf(1, 4))
        val dates = RepeatRules.occurrenceStarts(start, rule, start, LocalDate.of(2026, 6, 15))
        assertEquals(
            listOf(
                LocalDate.of(2026, 6, 1),
                LocalDate.of(2026, 6, 4),
                LocalDate.of(2026, 6, 8),
                LocalDate.of(2026, 6, 11),
                LocalDate.of(2026, 6, 15)
            ),
            dates
        )
        assertEquals(setOf(1, 4), RepeatRules.selectedWeekdays(rule))
        assertEquals(RepeatRules.WEEKDAYS, RepeatRules.onWeekdays(listOf(1, 2, 3, 4, 5)))
    }

    @Test
    fun repeatingTaskAdvancesUsingNewRules() {
        val friday = LocalDate.of(2026, 6, 5)
        assertEquals(
            LocalDate.of(2026, 6, 8),
            RepeatRules.advanceTaskDate(friday, RepeatRules.WEEKDAYS, friday)
        )
    }
}
