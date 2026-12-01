package com.arturojorge.jarvis.calendar

import com.arturojorge.jarvis.chat.EventProposal
import com.arturojorge.jarvis.chat.Repeat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    private val timedProposal = EventProposal("Inglés", false, LocalDate.of(2026, 3, 2), LocalTime.of(18, 0), LocalTime.of(19, 30), null)

    @Test fun body_without_repeat_has_no_recurrence() {
        val o = Json.parseToJsonElement(eventRequestBody(timedProposal, ZoneOffset.ofHours(-3))).jsonObject
        assertNull(o["recurrence"])
        assertEquals("2026-03-02T18:00:00-03:00", o["start"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
    }

    @Test fun body_with_repeat_has_rule() {
        val p = timedProposal.copy(repeat = Repeat(setOf(DayOfWeek.MONDAY), LocalDate.of(2026, 6, 29)))
        val o = Json.parseToJsonElement(eventRequestBody(p, ZoneOffset.ofHours(-3))).jsonObject
        assertEquals(listOf("RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20260630T025959Z"), o["recurrence"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test fun all_day_series_has_date_rule_and_time_zone() {
        val p = EventProposal("Feria", true, LocalDate.of(2026, 3, 6), null, null, null, Repeat(setOf(DayOfWeek.FRIDAY), LocalDate.of(2026, 6, 26)))
        val o = Json.parseToJsonElement(eventRequestBody(p, ZoneId.of("America/Argentina/Buenos_Aires"))).jsonObject
        assertEquals("2026-03-06", o["start"]!!.jsonObject["date"]!!.jsonPrimitive.content)
        assertEquals("America/Argentina/Buenos_Aires", o["start"]!!.jsonObject["timeZone"]!!.jsonPrimitive.content)
        assertEquals("RRULE:FREQ=WEEKLY;BYDAY=FR;UNTIL=20260626", o["recurrence"]!!.jsonArray.single().jsonPrimitive.content)
    }
}
