package com.forest.app

import com.forest.app.domain.LeadTime
import com.forest.app.domain.LeadUnit
import com.forest.app.domain.ReminderRules
import com.forest.app.domain.ReminderSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderEngineTest {
    private val zone = ZoneId.of("Europe/Vilnius")
    private val now = ZonedDateTime.of(2026, 6, 1, 12, 0, 0, 0, zone)

    private fun spec(offsets: String = ReminderRules.DEFAULT_OFFSETS, time: String = "09:00", enabled: Boolean = true) =
        ReminderSpec(enabled = enabled, offsets = offsets, reminderTime = time)

    @Test
    fun defaultAllDayEventFiresThreeDaysAndOneDayBeforeAtNine() {
        val triggers = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 24),
            time = null,
            allDay = true,
            spec = spec(),
            zone = zone,
            now = now
        )
        assertEquals(2, triggers.size)
        assertEquals(ZonedDateTime.of(2026, 6, 21, 9, 0, 0, 0, zone), triggers[0].at)
        assertEquals(ZonedDateTime.of(2026, 6, 23, 9, 0, 0, 0, zone), triggers[1].at)
        assertEquals(listOf("d3", "d1"), triggers.map { it.token })
    }

    @Test
    fun defaultTimedEventKeepsNineOClockForDayBasedLeadTimes() {
        val triggers = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 24),
            time = LocalTime.of(18, 0),
            allDay = false,
            spec = spec(),
            zone = zone,
            now = now
        )
        assertEquals(2, triggers.size)
        assertEquals(ZonedDateTime.of(2026, 6, 21, 9, 0, 0, 0, zone), triggers[0].at)
        assertEquals(ZonedDateTime.of(2026, 6, 23, 9, 0, 0, 0, zone), triggers[1].at)
    }

    @Test
    fun atStartFiresAtTheEventTimeOnlyForTimedItems() {
        val timed = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 24),
            time = LocalTime.of(18, 0),
            allDay = false,
            spec = spec("h0"),
            zone = zone,
            now = now
        )
        assertEquals(1, timed.size)
        assertEquals(ZonedDateTime.of(2026, 6, 24, 18, 0, 0, 0, zone), timed[0].at)

        val allDay = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 24),
            time = null,
            allDay = true,
            spec = spec("h0", "08:15"),
            zone = zone,
            now = now
        )
        assertEquals(ZonedDateTime.of(2026, 6, 24, 8, 15, 0, 0, zone), allDay[0].at)
    }

    @Test
    fun hourLeadTimesCountBackFromTheStartTime() {
        val triggers = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 24),
            time = LocalTime.of(18, 0),
            allDay = false,
            spec = spec("h2"),
            zone = zone,
            now = now
        )
        assertEquals(1, triggers.size)
        assertEquals(ZonedDateTime.of(2026, 6, 24, 16, 0, 0, 0, zone), triggers[0].at)
    }

    @Test
    fun mixedLeadTimesAreDoneFirstAndTriggeredInTimeOrder() {
        val triggers = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 24),
            time = LocalTime.of(18, 0),
            allDay = false,
            spec = spec("h2,d1,d3,h0"),
            zone = zone,
            now = now
        )
        assertEquals(listOf("d3", "d1", "h2", "h0"), triggers.map { it.token })
        assertEquals(
            listOf(
                ZonedDateTime.of(2026, 6, 21, 9, 0, 0, 0, zone),
                ZonedDateTime.of(2026, 6, 23, 9, 0, 0, 0, zone),
                ZonedDateTime.of(2026, 6, 24, 16, 0, 0, 0, zone),
                ZonedDateTime.of(2026, 6, 24, 18, 0, 0, 0, zone)
            ),
            triggers.map { it.at }
        )
    }

    @Test
    fun disabledRemindersProduceNoTriggers() {
        val triggers = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 24),
            time = null,
            allDay = true,
            spec = spec(enabled = false),
            zone = zone,
            now = now
        )
        assertTrue(triggers.isEmpty())
    }

    @Test
    fun triggersInThePastAreSkipped() {
        // Event is 3 June 2026: the 3-day trigger (31 May, 09:00) has passed, the 1-day trigger (2 June, 09:00) has not.
        val triggers = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 3),
            time = null,
            allDay = true,
            spec = spec(),
            zone = zone,
            now = now
        )
        assertEquals(1, triggers.size)
        assertEquals("d1", triggers[0].token)
        assertEquals(ZonedDateTime.of(2026, 6, 2, 9, 0, 0, 0, zone), triggers[0].at)

        // Event is tomorrow at 09:00; now is 12:00, so nothing remains.
        val none = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 2),
            time = null,
            allDay = true,
            spec = spec(),
            zone = zone,
            now = now
        )
        assertTrue(none.isEmpty())
    }

    @Test
    fun taskWithoutTimeFiresAtReminderTimeAndTimedTaskFiresAtDueTime() {
        val allDayTask = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 24),
            time = null,
            allDay = true,
            spec = spec("h0", "09:00"),
            zone = zone,
            now = now
        )
        assertEquals(ZonedDateTime.of(2026, 6, 24, 9, 0, 0, 0, zone), allDayTask[0].at)

        val timedTask = ReminderRules.triggers(
            date = LocalDate.of(2026, 6, 24),
            time = LocalTime.of(18, 30),
            allDay = false,
            spec = spec("h0", "09:00"),
            zone = zone,
            now = now
        )
        assertEquals(ZonedDateTime.of(2026, 6, 24, 18, 30, 0, 0, zone), timedTask[0].at)
    }

    @Test
    fun dayReminderTimesStayAtNineAcrossDaylightSavingChanges() {
        // Lithuania switches to summer time on 29 March 2026 at 03:00.
        val beforeChange = ReminderRules.triggers(
            date = LocalDate.of(2026, 3, 29),
            time = null,
            allDay = true,
            spec = spec("d1"),
            zone = zone,
            now = ZonedDateTime.of(2026, 3, 1, 12, 0, 0, 0, zone)
        )
        val expectedBefore = ZonedDateTime.of(2026, 3, 28, 9, 0, 0, 0, zone)
        assertEquals(expectedBefore, beforeChange[0].at)
        assertEquals("+02:00", beforeChange[0].at.offset.id)

        val afterChange = ReminderRules.triggers(
            date = LocalDate.of(2026, 3, 30),
            time = null,
            allDay = true,
            spec = spec("d1"),
            zone = zone,
            now = ZonedDateTime.of(2026, 3, 1, 12, 0, 0, 0, zone)
        )
        val expectedAfter = ZonedDateTime.of(2026, 3, 29, 9, 0, 0, 0, zone)
        assertEquals(expectedAfter, afterChange[0].at)
        assertEquals("+03:00", afterChange[0].at.offset.id)
    }

    @Test
    fun encodeAndDecodeAreStable() {
        val encoded = ReminderRules.encode(listOf(LeadTime(LeadUnit.HOURS, 0), LeadTime(LeadUnit.DAYS, 1), LeadTime(LeadUnit.DAYS, 3), LeadTime(LeadUnit.DAYS, 1)))
        assertEquals("d3,d1,h0", encoded)
        assertEquals(listOf("d3", "d1", "h0"), ReminderRules.decode(encoded).map { it.token })
        assertEquals("d3,d1", ReminderRules.decode("bogus,d0,d999,h999,,d3,d1").let { ReminderRules.encode(it) })
        assertEquals("09:00", ReminderRules.formatTime(ReminderRules.parseTime("not-a-time")))
    }
}
