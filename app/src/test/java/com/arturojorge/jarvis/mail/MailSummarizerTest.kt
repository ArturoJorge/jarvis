package com.arturojorge.jarvis.mail

import com.anthropic.core.JsonValue
import com.anthropic.core.jsonMapper
import com.anthropic.models.messages.OutputConfig
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MailSummarizerTest {
    private val base = ZonedDateTime.of(2026, 11, 30, 8, 0, 0, 0, ZoneId.of("UTC"))
    private fun mail(i: Int) = MailItem("m$i", "t$i", "a$i@x.com", "Asunto $i", base.plusMinutes(i.toLong()), "fragmento $i")

    @Test fun batch_caps_at_50_newest_first() {
        val batch = prepareBatch((0 until 60).map(::mail).shuffled())
        assertEquals(50, batch.size)
        assertEquals("m59", batch.first().id)
    }

    @Test fun rules_included_in_prompt() {
        val p = buildMailPrompt(listOf(mail(1)), rules = listOf("facultad urgente"))
        assertTrue(p.contains("Preferencias del usuario sobre urgencia:"))
        assertTrue(p.contains("facultad urgente"))
        listOf("m1", "a1@x.com", "Asunto 1", "fragmento 1").forEach { assertTrue(it, p.contains(it)) }
    }

    @Test fun parses_structured_json() {
        val json = """{"resumenGeneral":"Dos mails","mails":[{"id":"m1","resumen":"Parcial","urgente":true,"motivo":"Facultad","extra":1}]}"""
        assertEquals(MailSummary("Dos mails", listOf(MailVerdict("m1", "Parcial", true, "Facultad"))), parseMailSummary(json))
    }

    @Test fun params_carry_hand_written_schema_and_medium_effort() {
        val out = buildMailParams("claude-haiku-5-5", listOf(mail(1)), emptyList()).outputConfig().get()
        assertEquals(OutputConfig.Effort.MEDIUM, out.effort().get())
        assertEquals(JsonValue.from("json_schema"), out.format().get()._type())
        val schema = out.format().get().schema()._additionalProperties()
        assertEquals(JsonValue.from(false), schema["additionalProperties"])
        assertEquals(JsonValue.from(listOf("resumenGeneral", "mails")), schema["required"])
        val item = jsonMapper().writeValueAsString(schema["properties"])
        assertTrue(item, item.contains(""""required":["id","resumen","urgente","motivo"]"""))
        assertTrue(item, item.contains(""""additionalProperties":false"""))
    }
}
