package com.arturojorge.jarvis.calendar

import com.arturojorge.jarvis.chat.EventChangeProposal
import com.arturojorge.jarvis.chat.EventDeleteProposal
import com.arturojorge.jarvis.chat.EventProposal
import com.arturojorge.jarvis.chat.EventRef
import com.arturojorge.jarvis.chat.Repeat
import com.arturojorge.jarvis.google.GoogleHttpException
import java.io.IOException
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class EventEditsTest {
    private val zone = ZoneId.of("America/Argentina/Buenos_Aires")
    private val today = LocalDate.of(2026, 12, 1) // martes
    private val rule = "RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20261231T025959Z"
    private val ten = LocalTime.of(10, 0)
    private val eleven = LocalTime.of(11, 0)

    private class FakeEventsApi(var seriesInfo: SeriesInfo?, val createError: Exception? = null, val rollbackError: Exception? = null) : EventsApi {
        val calls = mutableListOf<Pair<String, String>>()
        override suspend fun series(id: String) = seriesInfo.also { calls += "series" to id }
        override suspend fun patch(id: String, body: String) {
            calls += "patch $id" to body
            if (calls.count { it.first.startsWith("patch") } > 1) rollbackError?.let { throw it }
        }
        override suspend fun delete(id: String) { calls += "delete" to id }
        override suspend fun create(body: String) {
            calls += "create" to body
            createError?.let { throw it }
        }
        val writes get() = calls.filter { it.first != "series" }
    }

    private fun series(first: LocalDate) = SeriesInfo(rule, first, false, ten, eleven, "Gym")
    private val instance = EventRef("e2_20261207", "e2", "Gym", false, LocalDate.of(2026, 12, 7), ten, eleven)
    private val single = EventRef("e1", null, "Dentista", false, LocalDate.of(2026, 12, 3), ten, eleven)
    private val newTimes = EventProposal("Gym fuerte", false, LocalDate.of(2026, 12, 7), LocalTime.of(15, 0), LocalTime.of(16, 0), null, Repeat(setOf(MONDAY, WEDNESDAY), LocalDate.of(2026, 12, 30)))

    private fun obj(body: String) = Json.parseToJsonElement(body).jsonObject

    @Test fun delete_series_started_before_only_truncates() = runTest {
        val api = FakeEventsApi(series(LocalDate.of(2026, 11, 2)))
        applyDelete(api, EventDeleteProposal(instance, true), today, zone)
        assertEquals(listOf("patch e2" to """{"recurrence":["RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20261201T025959Z"]}"""), api.writes)
    }

    @Test fun delete_series_starting_tomorrow_deletes_it() = runTest {
        val api = FakeEventsApi(series(LocalDate.of(2026, 12, 2)))
        applyDelete(api, EventDeleteProposal(instance, true), today, zone)
        assertEquals(listOf("delete" to "e2"), api.writes)
    }

    @Test fun delete_series_starting_today_deletes_it() = runTest {
        val api = FakeEventsApi(series(today))
        applyDelete(api, EventDeleteProposal(instance, true), today, zone)
        assertEquals(listOf("delete" to "e2"), api.writes)
    }

    @Test fun change_series_started_before_truncates_and_creates_from_today() = runTest {
        val api = FakeEventsApi(series(LocalDate.of(2026, 11, 2)))
        applyChange(api, EventChangeProposal(instance, newTimes, true), today, zone)
        val w = api.writes
        assertEquals(2, w.size)
        assertEquals("patch e2" to """{"recurrence":["RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20261201T025959Z"]}""", w[0])
        assertEquals("create", w[1].first)
        val created = obj(w[1].second)
        assertEquals("Gym fuerte", created["summary"]!!.jsonPrimitive.content)
        // Primer lunes o miércoles >= martes 1/12 es el miércoles 2/12, a la hora nueva.
        assertEquals("2026-12-02T15:00:00-03:00", created["start"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
        assertEquals("2026-12-02T16:00:00-03:00", created["end"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
        assertEquals("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20261231T025959Z", created["recurrence"]!!.jsonArray[0].jsonPrimitive.content)
    }

    @Test fun change_series_create_fails_restores_rule_and_rethrows() = runTest {
        val boom = IOException("sin red")
        val api = FakeEventsApi(series(LocalDate.of(2026, 11, 2)), boom)
        try {
            applyChange(api, EventChangeProposal(instance, newTimes, true), today, zone)
            fail("debía lanzar")
        } catch (e: IOException) {
            assertSame(boom, e)
        }
        val w = api.writes
        assertEquals(3, w.size)
        assertEquals("patch e2" to """{"recurrence":["$rule"]}""", w[2])
    }

    @Test fun truncate_and_rollback_keep_exdate() = runTest {
        val exdate = "EXDATE;TZID=America/Argentina/Buenos_Aires:20261109T100000"
        val s = series(LocalDate.of(2026, 11, 2)).copy(recurrence = listOf(exdate, rule))
        val api = FakeEventsApi(s, IOException("sin red"))
        runCatching { applyChange(api, EventChangeProposal(instance, newTimes, true), today, zone) }
        val w = api.writes
        assertEquals("patch e2" to """{"recurrence":["$exdate","RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20261201T025959Z"]}""", w[0])
        assertEquals("patch e2" to """{"recurrence":["$exdate","$rule"]}""", w[2])
    }

    @Test fun delete_truncation_keeps_exdate() = runTest {
        val s = series(LocalDate.of(2026, 11, 2)).copy(recurrence = listOf(rule, "EXDATE:20261109T130000Z"))
        val api = FakeEventsApi(s)
        applyDelete(api, EventDeleteProposal(instance, true), today, zone)
        assertEquals(listOf("patch e2" to """{"recurrence":["RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20261201T025959Z","EXDATE:20261109T130000Z"]}"""), api.writes)
    }

    @Test fun failed_rollback_still_rethrows_original() = runTest {
        val boom = IOException("sin red")
        val api = FakeEventsApi(series(LocalDate.of(2026, 11, 2)), boom, IOException("rollback"))
        try {
            applyChange(api, EventChangeProposal(instance, newTimes, true), today, zone)
            fail("debía lanzar")
        } catch (e: IOException) {
            assertSame(boom, e)
        }
        assertEquals(3, api.writes.size)
    }

    @Test fun change_series_starting_today_patches_master() = runTest {
        val api = FakeEventsApi(series(today))
        applyChange(api, EventChangeProposal(instance, newTimes, true), today, zone)
        val w = api.writes
        assertEquals(1, w.size)
        assertEquals("patch e2", w[0].first)
        assertEquals("2026-12-01T15:00:00-03:00", obj(w[0].second)["start"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
    }

    @Test fun change_series_starting_later_patches_master_keeping_its_start_date() = runTest {
        val api = FakeEventsApi(series(LocalDate.of(2026, 12, 2)))
        applyChange(api, EventChangeProposal(instance, newTimes, true), today, zone)
        val w = api.writes
        assertEquals(1, w.size)
        assertEquals("patch e2", w[0].first)
        val body = obj(w[0].second)
        assertEquals("Gym fuerte", body["summary"]!!.jsonPrimitive.content)
        val start = body["start"]!!.jsonObject
        assertEquals("2026-12-02T15:00:00-03:00", start["dateTime"]!!.jsonPrimitive.content)
        assertEquals(zone.id, start["timeZone"]!!.jsonPrimitive.content)
        assertEquals("2026-12-02T16:00:00-03:00", body["end"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
        assertTrue("no toca la regla", "recurrence" !in body)
    }

    @Test fun series_gone_throws_410() = runTest {
        val api = FakeEventsApi(null)
        try {
            applyDelete(api, EventDeleteProposal(instance, true), today, zone)
            fail("debía lanzar")
        } catch (e: GoogleHttpException) {
            assertEquals(410, e.code)
        }
        assertEquals(emptyList<Pair<String, String>>(), api.writes)
    }

    @Test fun change_single_patches_event() = runTest {
        val api = FakeEventsApi(null)
        val updated = EventProposal("Dentista", false, LocalDate.of(2026, 12, 4), LocalTime.of(9, 0), LocalTime.of(9, 30), null)
        applyChange(api, EventChangeProposal(single, updated, false), today, zone)
        assertEquals(1, api.calls.size)
        assertEquals("patch e1", api.calls[0].first)
        val body = obj(api.calls[0].second)
        assertTrue("el título no cambió", "summary" !in body)
        assertEquals("2026-12-04T09:00:00-03:00", body["start"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
        assertEquals("2026-12-04T09:30:00-03:00", body["end"]!!.jsonObject["dateTime"]!!.jsonPrimitive.content)
    }

    @Test fun change_single_to_all_day_uses_dates() = runTest {
        val api = FakeEventsApi(null)
        val updated = EventProposal("Dentista", true, LocalDate.of(2026, 12, 4), null, null, null)
        applyChange(api, EventChangeProposal(single, updated, false), today, zone)
        val body = obj(api.calls[0].second)
        assertEquals("2026-12-04", body["start"]!!.jsonObject["date"]!!.jsonPrimitive.content)
        assertEquals("2026-12-05", body["end"]!!.jsonObject["date"]!!.jsonPrimitive.content)
    }

    @Test fun delete_single_deletes_event() = runTest {
        val api = FakeEventsApi(null)
        applyDelete(api, EventDeleteProposal(single, false), today, zone)
        assertEquals(listOf("delete" to "e1"), api.calls)
    }

    private suspend fun assertGone(block: suspend () -> Unit) {
        try { block(); fail("debía lanzar") } catch (e: GoogleHttpException) { assertEquals(410, e.code) }
    }

    @Test fun delete_series_already_ended_writes_nothing() = runTest {
        // UNTIL 15/11, anterior a ayer: cortar a ayer la alargaría hacia el pasado.
        val s = series(LocalDate.of(2026, 11, 2)).copy(rule = "RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20261115T025959Z")
        val api = FakeEventsApi(s.copy(recurrence = listOf(s.rule)))
        applyDelete(api, EventDeleteProposal(instance, true), today, zone)
        assertEquals(emptyList<Pair<String, String>>(), api.writes)
    }

    @Test fun delete_count_series_writes_nothing() = runTest {
        val s = series(LocalDate.of(2026, 11, 2)).copy(rule = "RRULE:FREQ=WEEKLY;BYDAY=MO;COUNT=3")
        val api = FakeEventsApi(s.copy(recurrence = listOf(s.rule)))
        applyDelete(api, EventDeleteProposal(instance, true), today, zone)
        assertEquals(emptyList<Pair<String, String>>(), api.writes)
    }

    @Test fun change_count_series_is_gone_and_writes_nothing() = runTest {
        val s = series(LocalDate.of(2026, 11, 2)).copy(rule = "RRULE:FREQ=WEEKLY;BYDAY=MO;COUNT=30")
        val api = FakeEventsApi(s.copy(recurrence = listOf(s.rule)))
        assertGone { applyChange(api, EventChangeProposal(instance, newTimes, true), today, zone) }
        assertEquals(emptyList<Pair<String, String>>(), api.writes)
    }

    @Test fun change_series_ending_yesterday_is_gone_and_writes_nothing() = runTest {
        val s = series(LocalDate.of(2026, 11, 2)).copy(rule = "RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20261201T025959Z")
        val api = FakeEventsApi(s.copy(recurrence = listOf(s.rule)))
        assertGone { applyChange(api, EventChangeProposal(instance, newTimes, true), today, zone) }
        assertEquals(emptyList<Pair<String, String>>(), api.writes)
    }

    @Test fun rename_single_sends_only_title() = runTest {
        val api = FakeEventsApi(null)
        val updated = EventProposal("Dentista nuevo", false, single.date, ten, eleven, null)
        applyChange(api, EventChangeProposal(single, updated, false), today, zone)
        assertEquals(listOf("patch e1" to """{"summary":"Dentista nuevo"}"""), api.writes)
    }

    @Test fun rename_future_series_sends_only_title() = runTest {
        val api = FakeEventsApi(series(LocalDate.of(2026, 12, 2)))
        applyChange(api, EventChangeProposal(instance, newTimes.copy(start = ten, end = eleven), true), today, zone)
        assertEquals(listOf("patch e2" to """{"summary":"Gym fuerte"}"""), api.writes)
    }
}
