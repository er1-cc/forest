package com.forest.app

import com.forest.app.domain.HolidayKind
import com.forest.app.domain.Holidays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HolidayEngineTest {

    @Test
    fun easterDatesMatchKnownYears() {
        assertEquals(LocalDate.of(2024, 3, 31), Holidays.easterSunday(2024))
        assertEquals(LocalDate.of(2025, 4, 20), Holidays.easterSunday(2025))
        assertEquals(LocalDate.of(2026, 4, 5), Holidays.easterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), Holidays.easterSunday(2027))
        assertEquals(LocalDate.of(2028, 4, 16), Holidays.easterSunday(2028))
        assertEquals(LocalDate.of(2038, 4, 25), Holidays.easterSunday(2038))
    }

    @Test
    fun publicHolidaysIn2026AreTheSixteenDaysOff() {
        val publicDates = Holidays.occurrences(2026)
            .filter { it.holiday.kind == HolidayKind.PUBLIC }
            .map { it.date }
        val expected = listOf(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 2, 16),
            LocalDate.of(2026, 3, 11),
            LocalDate.of(2026, 4, 5),
            LocalDate.of(2026, 4, 6),
            LocalDate.of(2026, 5, 1),
            LocalDate.of(2026, 5, 3),
            LocalDate.of(2026, 6, 7),
            LocalDate.of(2026, 6, 24),
            LocalDate.of(2026, 7, 6),
            LocalDate.of(2026, 8, 15),
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 11, 2),
            LocalDate.of(2026, 12, 24),
            LocalDate.of(2026, 12, 25),
            LocalDate.of(2026, 12, 26)
        )
        assertEquals(16, publicDates.size)
        assertEquals(expected, publicDates)
    }

    @Test
    fun goodFridayIsNotAPublicHoliday() {
        val publicDates = Holidays.occurrences(2026)
            .filter { it.holiday.kind == HolidayKind.PUBLIC }
            .map { it.date }
        assertFalse(LocalDate.of(2026, 4, 3) in publicDates)
    }

    @Test
    fun movingHolidaysFollowTheirRules() {
        assertEquals(LocalDate.of(2027, 5, 2), Holidays.dateFor(Holidays.byId("mothers_day")!!, 2027))
        assertEquals(LocalDate.of(2027, 6, 6), Holidays.dateFor(Holidays.byId("fathers_day")!!, 2027))
        assertEquals(LocalDate.of(2028, 5, 7), Holidays.dateFor(Holidays.byId("mothers_day")!!, 2028))
        assertEquals(LocalDate.of(2028, 6, 4), Holidays.dateFor(Holidays.byId("fathers_day")!!, 2028))
        assertEquals(LocalDate.of(2027, 3, 29), Holidays.dateFor(Holidays.byId("easter_monday")!!, 2027))
    }

    @Test
    fun everyYearHasSixteenPublicAndTwelveCommemorativeDays() {
        for (year in 2024..2040) {
            val all = Holidays.occurrences(year)
            assertEquals("public count in $year", 16, all.count { it.holiday.kind == HolidayKind.PUBLIC })
            assertEquals("commemoration count in $year", 12, all.count { it.holiday.kind == HolidayKind.COMMEMORATION })
            assertEquals(28, all.size)
        }
        assertEquals(Holidays.all.size, Holidays.all.map { it.id }.toSet().size)
        assertEquals(28, Holidays.all.size)
        assertTrue(Holidays.all.any { it.id == "defenders" && it.kind == HolidayKind.COMMEMORATION })
        assertTrue(Holidays.all.any { it.id == "new_year" && it.kind == HolidayKind.PUBLIC })
    }

    @Test
    fun nextOccurrenceCrossesTheYearBoundary() {
        val nextNewYear = Holidays.nextOccurrence("new_year", LocalDate.of(2026, 12, 31))
        assertNotNull(nextNewYear)
        assertEquals(LocalDate.of(2027, 1, 1), nextNewYear!!.date)

        val onTheDay = Holidays.nextOccurrence("new_year", LocalDate.of(2027, 1, 1))
        assertEquals(LocalDate.of(2027, 1, 1), onTheDay!!.date)

        val defenders = Holidays.nextOccurrence("defenders", LocalDate.of(2026, 12, 17))
        assertEquals(LocalDate.of(2027, 1, 13), defenders!!.date)
    }

    @Test
    fun occurrencesBetweenDatesFiltersCorrectly() {
        val start = LocalDate.of(2026, 12, 20)
        val end = LocalDate.of(2027, 1, 15)
        val dates = Holidays.occurrences(start, end).map { it.date }
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 24),
                LocalDate.of(2026, 12, 25),
                LocalDate.of(2026, 12, 26),
                LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 1, 13)
            ),
            dates
        )
    }
}
