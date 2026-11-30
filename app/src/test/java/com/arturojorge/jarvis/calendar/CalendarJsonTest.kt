package com.arturojorge.jarvis.calendar

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarJsonTest {
    private val zone = ZoneId.of("America/Argentina/Buenos_Aires")

    @Test
    fun timed_event_parsed_in_phone_zone() {
        val json = """{"kind":"calendar#events","items":[{"id":"a","summary":"Reunión",
            "start":{"dateTime":"2026-12-03T12:00:00Z"},"end":{"dateTime":"2026-12-03T13:00:00Z"}}]}"""
        val e = parseEvents(json, zone).single()
        assertEquals(9, e.start!!.hour)
        assertEquals(LocalDate.of(2026, 12, 3), e.date)
        assertEquals(false, e.allDay)
    }

    @Test
    fun all_day_event_parsed() {
        val json = """{"items":[{"id":"b","summary":"Feriado",
            "start":{"date":"2026-12-05"},"end":{"date":"2026-12-06"}}]}"""
        val e = parseEvents(json, zone).single()
        assertTrue(e.allDay)
        assertEquals(LocalDate.of(2026, 12, 5), e.date)
    }

    @Test
    fun missing_summary_becomes_sin_titulo() {
        val json = """{"items":[{"id":"c","start":{"date":"2026-12-05"},"end":{"date":"2026-12-06"}}]}"""
        assertEquals("(sin título)", parseEvents(json, zone).single().title)
    }

    @Test
    fun cancelled_events_skipped() {
        val json = """{"items":[{"id":"d","status":"cancelled"}]}"""
        assertTrue(parseEvents(json, zone).isEmpty())
    }

    @Test
    fun malformed_event_is_skipped() {
        val json = """{"items":[{"id":"x","start":{}},{"summary":"sin id","start":{"date":"2026-12-05"}},
            {"id":"ok","start":{"date":"2026-12-05"}}]}"""
        assertEquals(listOf("ok"), parseEvents(json, zone).map { it.id })
    }
}
