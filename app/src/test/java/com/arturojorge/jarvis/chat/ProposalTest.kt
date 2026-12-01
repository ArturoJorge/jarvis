package com.arturojorge.jarvis.chat

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProposalTest {
    private fun input(vararg pairs: Pair<String, Any>) = JsonObject(
        pairs.associate { (k, v) ->
            k to when (v) {
                is Boolean -> JsonPrimitive(v)
                is List<*> -> JsonArray(v.map { JsonPrimitive(it.toString()) })
                else -> JsonPrimitive(v.toString())
            }
        },
    )

    /** Evento con hora válido (lunes 2/3/2026 18:00); los pares dados lo pisan o completan. */
    private fun base(vararg extra: Pair<String, Any>) =
        input(*(mapOf<String, Any>("titulo" to "Inglés", "todo_el_dia" to false, "fecha" to "2026-03-02", "inicio" to "18:00") + extra.toMap()).toList().toTypedArray())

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

    @Test fun weekly_moves_start_to_first_chosen_day() {
        val p = parseEventProposal(base("fecha" to "2026-03-01", "fin" to "19:30", "dias" to listOf("lunes", "miercoles"), "hasta" to "2026-06-29")).getOrThrow()
        assertEquals(LocalDate.of(2026, 3, 2), p.date)
        assertEquals(Repeat(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), LocalDate.of(2026, 6, 29)), p.repeat)
    }

    @Test fun day_names_ignore_case_and_accents() = assertEquals(
        setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY),
        parseEventProposal(base("dias" to listOf("Miércoles", "SÁBADO"), "hasta" to "2026-06-29")).getOrThrow().repeat!!.days,
    )

    @Test fun days_without_until_is_error() = assertTrue(parseEventProposal(base("dias" to listOf("lunes"))).isFailure)
    @Test fun until_without_days_is_error() = assertTrue(parseEventProposal(base("hasta" to "2026-06-29")).isFailure)
    @Test fun empty_days_is_error() = assertTrue(parseEventProposal(base("dias" to emptyList<String>(), "hasta" to "2026-06-29")).isFailure)
    @Test fun unknown_day_is_error() = assertTrue(parseEventProposal(base("dias" to listOf("lunez"), "hasta" to "2026-06-29")).isFailure)

    @Test fun until_before_first_class_is_error() =
        assertTrue(parseEventProposal(base("fecha" to "2026-03-01", "dias" to listOf("lunes"), "hasta" to "2026-03-01")).isFailure)

    @Test fun no_repeat_keeps_v1_shape() = assertNull(parseEventProposal(base()).getOrThrow().repeat)

    @Test fun rule_timed_until_end_of_day_in_utc() = assertEquals(
        "RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20260630T025959Z",
        recurrenceRule(Repeat(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY), LocalDate.of(2026, 6, 29)), false, ZoneOffset.ofHours(-3)),
    )

    @Test fun rule_all_day_uses_date() = assertEquals(
        "RRULE:FREQ=WEEKLY;BYDAY=FR;UNTIL=20260629",
        recurrenceRule(Repeat(setOf(DayOfWeek.FRIDAY), LocalDate.of(2026, 6, 29)), true, ZoneOffset.ofHours(-3)),
    )

    @Test fun labels() {
        assertEquals("Todos los martes", repeatLabel(setOf(DayOfWeek.TUESDAY)))
        assertEquals("Todos los lunes y miércoles", repeatLabel(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY)))
        assertEquals("Todos los lunes, miércoles y viernes", repeatLabel(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)))
        assertEquals("Todos los sábados y domingos", repeatLabel(setOf(DayOfWeek.SUNDAY, DayOfWeek.SATURDAY)))
    }

    @Test fun task_valid() = assertEquals(
        TaskProposal("TP de Álgebra", LocalDate.of(2026, 12, 4), "Grupo 3"),
        parseTaskProposal(input("titulo" to " TP de Álgebra ", "fecha" to "2026-12-04", "notas" to "Grupo 3")).getOrThrow(),
    )

    @Test fun task_blank_title_is_error() =
        assertEquals("titulo no puede estar vacío", parseTaskProposal(input("titulo" to " ", "fecha" to "2026-12-04")).exceptionOrNull()?.message)

    @Test fun task_bad_date_is_error() =
        assertEquals("fecha inválida; usa yyyy-MM-dd", parseTaskProposal(input("titulo" to "TP", "fecha" to "4/12")).exceptionOrNull()?.message)

    private val ref = EventRef("e1", null, "Reunión", false, LocalDate.of(2026, 12, 1), LocalTime.of(10, 0), LocalTime.of(11, 0))
    private val upd = EventProposal("Reunión", false, LocalDate.of(2026, 12, 1), LocalTime.of(16, 0), LocalTime.of(17, 0), null)

    @Test fun change_summary_single_and_series() {
        assertEquals("Cambiar: Reunión · mar 1/12 · 10:00–11:00 → mar 1/12 · 16:00–17:00", changeSummary(EventChangeProposal(ref, upd, false)))
        assertTrue(changeSummary(EventChangeProposal(ref, upd, true)).startsWith("Desde hoy: Cambiar: "))
    }

    @Test fun delete_summary_texts() {
        assertEquals("Borrar: Reunión · mar 1/12 · 10:00–11:00", deleteSummary(EventDeleteProposal(ref, false)))
        assertEquals("Borrar la serie desde hoy: Todo · mar 1/12 · Todo el día (todas las fechas siguientes)", deleteSummary(EventDeleteProposal(ref.copy(title = "Todo", allDay = true, start = null, end = null), true)))
    }
}
