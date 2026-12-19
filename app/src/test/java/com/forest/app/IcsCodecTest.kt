package com.forest.app

import com.forest.app.data.EventEntity
import com.forest.app.domain.IcsCodec
import com.forest.app.domain.RepeatRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsCodecTest {

    @Test
    fun allDayRepeatingEventRoundTrips() {
        val event = EventEntity(
            id = 7,
            title = "Team day, planning",
            note = "Bring notes\nSecond line",
            allDay = true,
            startDate = "2026-12-24",
            endDate = "2026-12-26",
            repeatRule = RepeatRules.onWeekdays(listOf(1, 3, 5))
        )
        val ics = IcsCodec.encode(listOf(event))
        assertTrue(ics.contains("BEGIN:VEVENT"))
        assertTrue(ics.contains("RRULE:FREQ=WEEKLY;BYDAY=MO,WE,FR"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20261227"))

        val decoded = IcsCodec.decode(ics)
        assertEquals(1, decoded.size)
        val copy = decoded.first()
        assertEquals("Team day, planning", copy.title)
        assertEquals("Bring notes\nSecond line", copy.note)
        assertTrue(copy.allDay)
        assertEquals("2026-12-24", copy.startDate)
        assertEquals("2026-12-26", copy.endDate)
        assertEquals(RepeatRules.onWeekdays(listOf(1, 3, 5)), copy.repeatRule)
        assertNull(copy.startTime)
        assertNull(copy.id.takeIf { it != 0L })
    }

    @Test
    fun timedEventAndCustomIntervalRoundTrip() {
        val event = EventEntity(
            id = 1,
            title = "Stand-up",
            allDay = false,
            startDate = "2026-12-19",
            startTime = "09:30",
            endDate = "2026-12-19",
            endTime = "10:15",
            repeatRule = RepeatRules.everyDays(3)
        )
        val ics = IcsCodec.encode(listOf(event))
        assertTrue(ics.contains("RRULE:FREQ=DAILY;INTERVAL=3"))
        val copy = IcsCodec.decode(ics).first()
        assertEquals("Stand-up", copy.title)
        assertEquals(false, copy.allDay)
        assertEquals("09:30", copy.startTime)
        assertEquals("10:15", copy.endTime)
        assertEquals(RepeatRules.everyDays(3), copy.repeatRule)
    }

    @Test
    fun invalidFileThrows() {
        val failed = runCatching { IcsCodec.decode("hello world") }.isFailure
        assertTrue(failed)
    }
}
