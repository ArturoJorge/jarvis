package com.arturojorge.jarvis.week

import com.arturojorge.jarvis.calendar.CalendarEvent
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class WeekVizTest {
    private val monday = LocalDate.of(2026, 11, 30)
    private fun hours(vararg h: Double) = h.withIndex().associate { (i, v) -> monday.plusDays(i.toLong()) to v }

    @Test fun over_limit_is_strictly_greater() =
        assertEquals(listOf(monday.plusDays(2)), overLimitDays(hours(6.0, 2.0, 7.5, 0.0, 0.0, 0.0, 0.0), 6))

    @Test fun phrases() {
        assertEquals("23,5 h · ningún día pasa tu límite", weekPhrase(23.5, emptyList()))
        assertEquals("24 h · el miércoles pasa tu límite", weekPhrase(24.0, listOf(monday.plusDays(2))))
        assertEquals("30 h · el lunes y el miércoles pasan tu límite", weekPhrase(30.0, listOf(monday, monday.plusDays(2))))
        assertEquals("40 h · el lunes, el martes y el sábado pasan tu límite", weekPhrase(40.0, listOf(monday, monday.plusDays(1), monday.plusDays(5))))
        assertEquals("Semana libre", weekPhrase(0.0, emptyList()))
    }

    private val zone = ZoneId.of("UTC")
    private fun ev(h: Int, m: Int, minutes: Long, allDay: Boolean = false): CalendarEvent {
        val s = ZonedDateTime.of(2026, 12, 2, h, m, 0, 0, zone)
        return CalendarEvent("$h$m", "e", allDay, s.toLocalDate(), if (allDay) null else s, if (allDay) null else s.plusMinutes(minutes))
    }

    // 7:00 a 22:00 = 15 h; las fracciones van de 0 (7:00) a 1 (22:00).
    @Test fun blocks_are_clipped_to_7_22_and_skip_all_day() {
        val day = LocalDate.of(2026, 12, 2)
        val b = busyBlocks(listOf(ev(6, 0, 120), ev(12, 0, 90), ev(21, 0, 180), ev(0, 0, 0, allDay = true)), day, zone)
        assertEquals(listOf(0f to 1f / 15, 5f / 15 to 6.5f / 15, 14f / 15 to 1f), b)
    }

    @Test fun event_fully_outside_range_has_no_block() =
        assertEquals(emptyList<Pair<Float, Float>>(), busyBlocks(listOf(ev(22, 30, 60), ev(5, 0, 60)), LocalDate.of(2026, 12, 2), zone))
}
