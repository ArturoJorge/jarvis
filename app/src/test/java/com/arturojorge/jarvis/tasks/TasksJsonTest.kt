package com.arturojorge.jarvis.tasks

import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TasksJsonTest {
    @Test fun parse_keeps_utc_date() {
        val json = """{"items":[{"id":"a","title":"TP","status":"needsAction","due":"2026-12-04T00:00:00.000Z"}]}"""
        assertEquals(listOf(TaskItem("a", "TP", LocalDate.of(2026, 12, 4))), parseTasks(json))
    }

    @Test fun parse_skips_undated_completed_and_deleted() {
        val json = """{"items":[
            {"id":"a","title":"Sin fecha","status":"needsAction"},
            {"id":"b","title":"Hecha","status":"completed","due":"2026-12-04T00:00:00.000Z"},
            {"id":"c","title":"Borrada","status":"needsAction","deleted":true,"due":"2026-12-04T00:00:00.000Z"}]}"""
        assertEquals(emptyList<TaskItem>(), parseTasks(json))
    }

    @Test fun parse_empty_response() = assertEquals(emptyList<TaskItem>(), parseTasks("""{"kind":"tasks#tasks"}"""))

    @Test fun week_filter_includes_overdue_and_until_sunday() {
        val t = listOf(8, 7, 6, 28).map { d ->
            val date = if (d == 28) LocalDate.of(2026, 11, 28) else LocalDate.of(2026, 12, d)
            TaskItem("$d", "T$d", date)
        }
        // Hoy jueves 3/12/2026: la semana termina el domingo 6/12.
        assertEquals(listOf("28", "6"), weekTasks(t, LocalDate.of(2026, 12, 3)).map { it.id })
    }

    @Test fun request_body_due_format() {
        val o = Json.parseToJsonElement(taskRequestBody("TP", LocalDate.of(2026, 12, 4), null)).jsonObject
        assertEquals("TP", o["title"]!!.jsonPrimitive.content)
        assertEquals("2026-12-04T00:00:00.000Z", o["due"]!!.jsonPrimitive.content)
        assertNull(o["notes"])
    }
}
