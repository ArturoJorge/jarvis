package com.arturojorge.jarvis.chat

import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProposalTest {
    private fun input(vararg pairs: Pair<String, Any>) = JsonObject(
        pairs.associate { (k, v) -> k to if (v is Boolean) JsonPrimitive(v) else JsonPrimitive(v.toString()) },
    )

    @Test fun timed_without_end_defaults_one_hour() {
        val p = parseEventProposal(input("titulo" to "Dentista", "todo_el_dia" to false, "fecha" to "2026-12-03", "inicio" to "17:00")).getOrThrow()
        assertEquals(EventProposal("Dentista", false, LocalDate.of(2026, 12, 3), LocalTime.of(17, 0), LocalTime.of(18, 0), null), p)
    }

    @Test fun all_day_ignores_times() {
        val p = parseEventProposal(input("titulo" to "Feriado", "todo_el_dia" to true, "fecha" to "2026-12-04")).getOrThrow()
        assertTrue(p.allDay)
        assertNull(p.start)
        assertNull(p.end)
    }

    @Test fun timed_without_start_is_error() {
        assertTrue(parseEventProposal(input("titulo" to "X", "todo_el_dia" to false, "fecha" to "2026-12-03")).isFailure)
    }

    @Test fun end_before_start_is_error() {
        val r = parseEventProposal(input("titulo" to "X", "todo_el_dia" to false, "fecha" to "2026-12-03", "inicio" to "17:00", "fin" to "16:00"))
        assertEquals("fin debe ser posterior a inicio", r.exceptionOrNull()?.message)
    }

    @Test fun bad_date_is_error() {
        assertTrue(parseEventProposal(input("titulo" to "X", "todo_el_dia" to true, "fecha" to "2026-02-30")).isFailure)
    }

    @Test fun blank_title_is_error() {
        assertTrue(parseEventProposal(input("titulo" to "  ", "todo_el_dia" to true, "fecha" to "2026-12-03")).isFailure)
    }
}
