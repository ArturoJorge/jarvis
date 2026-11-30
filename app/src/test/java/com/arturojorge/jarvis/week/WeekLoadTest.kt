package com.arturojorge.jarvis.week

import com.arturojorge.jarvis.calendar.CalendarEvent
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class WeekLoadTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val monday = LocalDate.of(2026, 11, 30)

    private fun z(d: Int, h: Int) = ZonedDateTime.of(2026, 12, d, h, 0, 0, 0, zone)
    private fun timed(s: ZonedDateTime, e: ZonedDateTime) =
        CalendarEvent("x", "t", false, s.toLocalDate(), s, e)

    @Test fun seven_days_always_present() {
        val r = hoursPerDay(emptyList(), monday, zone)
        assertEquals(7, r.size)
        assertEquals(List(7) { 0.0 }, monday.let { m -> List(7) { r[m.plusDays(it.toLong())] } })
    }

    @Test fun overlapping_events_are_merged() {
        val r = hoursPerDay(listOf(timed(z(1, 10), z(1, 12)), timed(z(1, 11), z(1, 13))), monday, zone)
        assertEquals(3.0, r[LocalDate.of(2026, 12, 1)]!!, 0.0)
    }

    @Test fun all_day_not_counted() {
        val e = CalendarEvent("x", "t", true, LocalDate.of(2026, 12, 1), null, null)
        assertEquals(0.0, hoursPerDay(listOf(e), monday, zone)[e.date]!!, 0.0)
    }

    @Test fun crossing_midnight_is_split() {
        val r = hoursPerDay(listOf(timed(z(1, 23), z(2, 1))), monday, zone)
        assertEquals(1.0, r[LocalDate.of(2026, 12, 1)]!!, 0.0)
        assertEquals(1.0, r[LocalDate.of(2026, 12, 2)]!!, 0.0)
    }
}
