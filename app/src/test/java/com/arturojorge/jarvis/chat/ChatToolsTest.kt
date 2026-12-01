package com.arturojorge.jarvis.chat

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import com.arturojorge.jarvis.settings.inMemoryDataStore
import com.arturojorge.jarvis.calendar.SeriesInfo
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatToolsTest {
    private val zone = ZoneId.of("UTC")
    private val rules = UrgencyRulesStore(inMemoryDataStore())
    private val day = LocalDate.of(2026, 12, 3)
    private val events = listOf(
        CalendarEvent("1", "Clase", false, day, day.atTime(9, 0).atZone(zone), day.atTime(10, 0).atZone(zone)),
        CalendarEvent("2", "Feriado", true, day, null, null),
    )
    private val calendar = object : CalendarRepository {
        override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime) = events
        override suspend fun createEvent(p: EventProposal) = error("no se usa")
        override suspend fun getEvent(id: String) = byId[id]
        override suspend fun getSeries(id: String) = seriesById[id]
        override suspend fun changeEvent(p: com.arturojorge.jarvis.chat.EventChangeProposal) = error("no se usa")
        override suspend fun deleteEvent(p: com.arturojorge.jarvis.chat.EventDeleteProposal) = error("no se usa")
    }
    private val today = LocalDate.of(2026, 12, 1)
    private val tools = ChatTools(calendar, rules, zone, { today })
    private val e1 = CalendarEvent("e1", "Dentista", false, day, day.atTime(15, 0).atZone(zone), day.atTime(16, 30).atZone(zone))
    private val inst = CalendarEvent("e2_20261203", "Clase", false, day, day.atTime(9, 0).atZone(zone), day.atTime(10, 0).atZone(zone), "e2")
    private val instEnded = inst.copy(id = "e3_20261203", seriesId = "e3")
    private val instCount = inst.copy(id = "e4_20261203", seriesId = "e4")
    private val trip = CalendarEvent("t1", "Viaje", true, LocalDate.of(2026, 12, 7), null, null, multiDay = true)
    private val byId = mapOf("e1" to e1, inst.id to inst, instEnded.id to instEnded, instCount.id to instCount, trip.id to trip)
    private val weekly = "RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20270630T000000Z"
    private val seriesById = mapOf(
        "e2" to SeriesInfo(weekly, LocalDate.of(2026, 9, 2), false, LocalTime.of(9, 0), LocalTime.of(10, 0), "Clase"),
        "e3" to SeriesInfo("RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20261101T000000Z", LocalDate.of(2026, 9, 2), false, LocalTime.of(9, 0), LocalTime.of(10, 0), "Clase"),
        "e4" to SeriesInfo("RRULE:FREQ=WEEKLY;BYDAY=MO;COUNT=10", LocalDate.of(2026, 9, 2), false, LocalTime.of(9, 0), LocalTime.of(10, 0), "Clase"),
    )

    private fun obj(vararg pairs: Pair<String, Any>) = JsonObject(
        pairs.associate { (k, v) -> k to if (v is Boolean) JsonPrimitive(v) else JsonPrimitive(v.toString()) },
    )

    @Test fun propose_valid_returns_pending_card() = runTest {
        val o = tools.dispatch("propose_event", obj("titulo" to "Dentista", "todo_el_dia" to false, "fecha" to "2026-12-03", "inicio" to "17:00"))
        assertFalse(o.isError)
        assertEquals("Propuesta mostrada al usuario; esperando su confirmación.", o.resultText)
        assertEquals(CardStatus.PENDING, (o.item as ChatItem.ProposalCard).status)
    }

    @Test fun propose_task_returns_pending_task_card() = runTest {
        val o = tools.dispatch("propose_task", obj("titulo" to "TP", "fecha" to "2026-12-04"))
        assertFalse(o.isError)
        val card = o.item as ChatItem.ProposalCard
        assertEquals(TaskProposal("TP", LocalDate.of(2026, 12, 4), null), card.proposal)
        assertEquals(CardStatus.PENDING, card.status)
    }

    @Test fun propose_invalid_returns_error_and_no_item() = runTest {
        val o = tools.dispatch("propose_event", obj("titulo" to "", "todo_el_dia" to true, "fecha" to "2026-12-03"))
        assertTrue(o.isError)
        assertNull(o.item)
    }

    @Test fun save_preference_adds_rule() = runTest {
        val o = tools.dispatch("save_mail_preference", obj("regla" to "Los mails de la facultad son urgentes"))
        assertEquals("Regla guardada.", o.resultText)
        assertEquals(ChatItem.RuleSaved("Los mails de la facultad son urgentes"), o.item)
        assertTrue(rules.rules.first().contains("Los mails de la facultad son urgentes"))
    }

    @Test fun save_duplicate_preference_says_so_and_has_no_undo_item() = runTest {
        tools.dispatch("save_mail_preference", obj("regla" to "Facultad urgente"))
        val o = tools.dispatch("save_mail_preference", obj("regla" to "facultad urgente"))
        assertEquals("Esa regla ya existía.", o.resultText)
        assertNull(o.item)
    }

    @Test fun save_preference_item_carries_normalized_rule() = runTest {
        val o = tools.dispatch("save_mail_preference", obj("regla" to "  Facultad urgente  "))
        assertEquals(ChatItem.RuleSaved("Facultad urgente"), o.item)
    }

    @Test fun list_events_includes_weekday() = runTest {
        val o = tools.dispatch("list_events", obj("desde" to "2026-12-03", "hasta" to "2026-12-03"))
        assertTrue(o.resultText, o.resultText.lines()[0].startsWith("2026-12-03 (jueves) "))
    }

    @Test fun list_events_formats_lines() = runTest {
        val o = tools.dispatch("list_events", obj("desde" to "2026-12-03", "hasta" to "2026-12-03"))
        val lines = o.resultText.lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("Clase"))
        assertTrue(lines[1].contains("Feriado"))
        assertNull(o.item)
    }

    @Test fun unknown_tool_is_error() = runTest {
        assertTrue(tools.dispatch("borrar_todo", obj()).isError)
    }

    @Test fun list_events_shows_ids() = runTest {
        val o = tools.dispatch("list_events", obj("desde" to "2026-12-03", "hasta" to "2026-12-03"))
        assertTrue(o.resultText.contains("Clase [id: 1]"))
    }

    @Test fun change_single_keeps_duration() = runTest {
        val o = tools.dispatch("propose_event_change", obj("id" to "e1", "inicio" to "16:00"))
        assertFalse(o.resultText, o.isError)
        val p = (o.item as ChatItem.ProposalCard).proposal as EventChangeProposal
        assertFalse(p.fromToday)
        assertEquals(LocalTime.of(16, 0), p.updated.start)
        assertEquals(LocalTime.of(17, 30), p.updated.end)
        assertEquals("Dentista", p.updated.title)
        assertEquals(null, p.updated.repeat)
    }

    @Test fun change_series_instance_carries_repeat() = runTest {
        val o = tools.dispatch("propose_event_change", obj("id" to "e2_20261203", "inicio" to "19:00"))
        assertFalse(o.resultText, o.isError)
        val p = (o.item as ChatItem.ProposalCard).proposal as EventChangeProposal
        assertTrue(p.fromToday)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), p.updated.repeat?.days)
        assertEquals(LocalDate.of(2027, 6, 30), p.updated.repeat?.until)
        assertEquals(LocalTime.of(20, 0), p.updated.end)
    }

    @Test fun change_series_date_is_rejected() = runTest {
        val o = tools.dispatch("propose_event_change", obj("id" to "e2_20261203", "fecha" to "2026-12-04"))
        assertTrue(o.isError)
        assertEquals("En una serie solo puedo cambiar el título, la hora y la duración.", o.resultText)
    }

    @Test fun change_unknown_id() = runTest {
        val o = tools.dispatch("propose_event_change", obj("id" to "nope"))
        assertEquals("No encontré ese evento.", o.resultText)
        assertTrue(o.isError)
    }

    @Test fun ended_series_is_rejected() = runTest {
        val o = tools.dispatch("propose_event_change", obj("id" to "e3_20261203", "inicio" to "10:00"))
        assertEquals("Esa serie ya terminó.", o.resultText)
        assertTrue(tools.dispatch("propose_event_delete", obj("id" to "e3_20261203")).isError)
    }

    @Test fun change_end_before_start_is_error() = runTest {
        assertTrue(tools.dispatch("propose_event_change", obj("id" to "e1", "fin" to "14:00")).isError)
    }

    @Test fun delete_series_instance() = runTest {
        val o = tools.dispatch("propose_event_delete", obj("id" to "e2_20261203"))
        val p = (o.item as ChatItem.ProposalCard).proposal as EventDeleteProposal
        assertTrue(p.fromToday)
        assertEquals("e2", p.target.seriesId)
    }

    @Test fun count_series_is_rejected() = runTest {
        val text = "No puedo editar esa serie desde Jarvis; hazlo en Google Calendar."
        val change = tools.dispatch("propose_event_change", obj("id" to "e4_20261203", "titulo" to "Otra"))
        assertEquals(text, change.resultText)
        assertTrue(change.isError)
        val delete = tools.dispatch("propose_event_delete", obj("id" to "e4_20261203"))
        assertEquals(text, delete.resultText)
        assertNull(delete.item)
    }

    @Test fun multi_day_date_change_is_rejected() = runTest {
        val o = tools.dispatch("propose_event_change", obj("id" to "t1", "fecha" to "2026-12-08"))
        assertTrue(o.isError)
        assertEquals("Ese evento dura varios días; cámbialo en Google Calendar.", o.resultText)
        assertTrue(tools.dispatch("propose_event_change", obj("id" to "t1", "todo_el_dia" to false, "inicio" to "10:00")).isError)
    }

    @Test fun multi_day_rename_is_allowed() = runTest {
        val o = tools.dispatch("propose_event_change", obj("id" to "t1", "titulo" to "Viaje a Mendoza", "fecha" to "2026-12-07"))
        assertFalse(o.resultText, o.isError)
        val p = (o.item as ChatItem.ProposalCard).proposal as EventChangeProposal
        assertEquals("Viaje a Mendoza", p.updated.title)
        assertEquals(LocalDate.of(2026, 12, 7), p.updated.date)
        assertTrue(p.updated.allDay)
    }
}


class ToJsonObjectTest {
    @Test fun sdk_input_converts_to_json_object() {
        val o = toJsonObject(com.anthropic.core.JsonValue.from(mapOf("titulo" to "Dentista", "todo_el_dia" to false)))
        assertEquals(JsonPrimitive("Dentista"), o["titulo"])
        assertEquals(JsonPrimitive(false), o["todo_el_dia"])
    }
}
