package com.arturojorge.jarvis.chat

import com.anthropic.core.jsonMapper
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageParam
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatHistoryTest {
    private val before = listOf(MessageParam.ofUser("el jueves a las 5 dentista"))

    // Desde JSON, como llega de la API: el builder del SDK exige campos de uso que no importan acá.
    private fun response(vararg text: String): Message {
        val content = text.joinToString(",") { """{"type":"text","text":"$it"}""" }
        return jsonMapper().readValue(
            """{"id":"msg_1","type":"message","role":"assistant","content":[$content],"model":"claude-haiku-5-5",""" +
                """"stop_reason":"end_turn","stop_sequence":null,"usage":{"input_tokens":1,"output_tokens":0}}""",
            Message::class.java,
        )
    }

    // Tras proponer, Claude a veces cierra el turno sin texto; un mensaje vacío en el medio del historial hace que la API rechace el siguiente pedido.
    @Test fun empty_final_response_is_not_added() = assertEquals(before, withAssistant(before, response()))

    @Test fun final_response_with_text_is_added() = assertEquals(2, withAssistant(before, response("Listo, revisa la tarjeta.")).size)
}
