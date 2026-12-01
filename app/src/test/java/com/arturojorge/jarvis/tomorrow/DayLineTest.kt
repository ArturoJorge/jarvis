package com.arturojorge.jarvis.tomorrow

import com.arturojorge.jarvis.calendar.CalendarEvent
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DayLineTest {
    private val zone = ZoneId.of("UTC")
    private val day = LocalDate.of(2026, 12, 1)
    private fun ev(id: String, h: Int, m: Int, minutes: Long): CalendarEvent {
        val s = ZonedDateTime.of(2026, 12, 1, h, m, 0, 0, zone)
        return CalendarEvent(id, id, false, day, s, s.plusMinutes(minutes))
    }
    // 6:00 a 24:00 en tramos de 15 min: 72 tramos; el tramo i empieza en 6:00 + 15 min * i.
    private fun slot(h: Int, m: Int) = (h - 6) * 4 + m / 15

    @Test fun empty_day_is_flat() = assertEquals(List(72) { 0f }, dayProfile(emptyList(), day, zone))

    @Test fun one_event_raises_its_slots() {
        val p = dayProfile(listOf(ev("a", 9, 0, 60)), day, zone)
        assertEquals(0f, p[slot(8, 45)])
        assertEquals(1f / 3, p[slot(9, 0)])
        assertEquals(1f / 3, p[slot(9, 45)])
        assertEquals(0f, p[slot(10, 0)])
    }

    @Test fun overlaps_stack_and_cap_at_three() {
        val p = dayProfile(List(5) { ev("$it", 14, 0, 30) }, day, zone)
        assertEquals(1f, p[slot(14, 0)])
        val two = dayProfile(listOf(ev("a", 14, 0, 30), ev("b", 14, 15, 30)), day, zone)
        assertEquals(2f / 3, two[slot(14, 15)])
    }

    @Test fun ignores_all_day_and_clips_to_range() {
        val allDay = CalendarEvent("f", "f", true, day, null, null)
        val early = ev("early", 5, 0, 90) // 5:00–6:30: solo cuenta desde 6:00
        val late = ev("late", 23, 30, 90) // hasta 1:00 del día siguiente: se corta a las 24
        val p = dayProfile(listOf(allDay, early, late), day, zone)
        assertEquals(1f / 3, p[0])
        assertEquals(0f, p[slot(6, 30)])
        assertEquals(1f / 3, p[71])
        assertEquals(72, p.size)
    }

    @Test fun description_for_talkback() {
        assertEquals("Hoy: 2 eventos, de 9:00 a 18:00", lineDescription("Hoy", listOf(ev("a", 9, 0, 60), ev("b", 17, 0, 60))))
        assertEquals("Mañana: 1 evento, de 14:30 a 15:00", lineDescription("Mañana", listOf(ev("a", 14, 30, 30))))
        assertEquals("Hoy: sin eventos con hora", lineDescription("Hoy", emptyList()))
    }

    @Test fun now_marker_fraction() {
        assertEquals(0.5f, nowFraction(ZonedDateTime.of(2026, 12, 1, 15, 0, 0, 0, zone))!!, 0.001f)
        assertEquals(null, nowFraction(ZonedDateTime.of(2026, 12, 1, 5, 0, 0, 0, zone)))
    }
}
