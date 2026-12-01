package com.arturojorge.jarvis.chat

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import com.arturojorge.jarvis.settings.inMemoryDataStore
import java.time.LocalDate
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
    }
    private val tools = ChatTools(calendar, rules, zone)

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
}

class ToJsonObjectTest {
    @Test fun sdk_input_converts_to_json_object() {
        val o = toJsonObject(com.anthropic.core.JsonValue.from(mapOf("titulo" to "Dentista", "todo_el_dia" to false)))
        assertEquals(JsonPrimitive("Dentista"), o["titulo"])
        assertEquals(JsonPrimitive(false), o["todo_el_dia"])
    }
}
