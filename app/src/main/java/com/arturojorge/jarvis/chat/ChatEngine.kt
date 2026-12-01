package com.arturojorge.jarvis.chat

import com.anthropic.client.AnthropicClient
import com.anthropic.helpers.MessageAccumulator
import com.anthropic.core.JsonValue
import com.fasterxml.jackson.databind.ObjectMapper
import com.anthropic.models.messages.CacheControlEphemeral
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.MessageParam
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.RawMessageStreamEvent
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.Tool
import com.anthropic.models.messages.ToolResultBlockParam
import com.arturojorge.jarvis.claude.MissingApiKeyException
import com.arturojorge.jarvis.claude.UsageKind
import com.arturojorge.jarvis.claude.UsageRecorder
import com.arturojorge.jarvis.claude.tokensOf
import com.arturojorge.jarvis.claude.rethrowFatal
import com.arturojorge.jarvis.claude.userMessageFor
import com.arturojorge.jarvis.settings.SettingsStore
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private val jackson = ObjectMapper()

/** Input de un tool_use (JsonValue del SDK) como JsonObject de kotlinx. */
internal fun toJsonObject(v: JsonValue): JsonObject = Json.parseToJsonElement(jackson.writeValueAsString(v)).jsonObject

/**
 * Agrega la respuesta final al historial, salvo que venga vacía: tras proponer, Claude a veces cierra el turno sin texto,
 * y un mensaje vacío en el medio del historial hace que la API rechace (400) el pedido siguiente.
 */
internal fun withAssistant(messages: List<MessageParam>, response: Message): List<MessageParam> =
    if (response.content().isEmpty()) messages else messages + response.toParam()

private val HUMAN_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy, HH:mm", Locale("es"))

// Sin reloj: cualquier cambio en el system invalidaría el caché de todo lo que sigue (la hora va en cada mensaje del usuario).
internal const val SYSTEM_PROMPT =
    "Eres Jarvis, asistente de agenda de un solo usuario. Cada mensaje del usuario empieza con la fecha y hora actuales entre corchetes. " +
        "Para crear eventos usa siempre propose_event; nunca digas que un evento quedó creado: el usuario lo confirma en la tarjeta. " +
        "Puedes crear eventos sueltos o series semanales (uno o varios días por semana, con fecha de fin, usando dias y hasta en propose_event). " +
        "Si piden una serie y no dicen hasta cuándo, pregunta antes de proponerla. Repeticiones diarias, mensuales, cada dos semanas o con excepciones no están soportadas: explícalo. " +
        "Para cambiar o borrar un evento usa primero list_events para obtener su id y luego propose_event_change o propose_event_delete; en eventos repetidos el cambio o borrado vale desde hoy y las fechas pasadas no cambian. Nunca digas que un evento quedó creado, cambiado o borrado: el usuario lo confirma en la tarjeta. " +
        "No se puede quitar una sola fecha de una serie: si lo piden, explícalo y ofrece borrar la serie desde hoy. " +
        "Para entregas o tareas con fecha usa propose_task; el usuario las ve y completa en la pestaña Semana. " +
        "Si el usuario te pide que ciertos mails se consideren (o no) urgentes, usa save_mail_preference. Responde en español, breve."

internal fun userTurnText(now: ZonedDateTime, text: String): String =
    "[Ahora: ${now.format(HUMAN_DATE)} · ${now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)} (${now.zone})]\n$text"

/** Caché: marca en la última herramienta (prefijo tools) y caché automática del pedido (crece con cada vuelta). */
internal fun buildChatParams(model: String, messages: List<MessageParam>, tools: List<Tool>): MessageCreateParams {
    val cache = CacheControlEphemeral.builder().build()
    return MessageCreateParams.builder()
        .model(model)
        .maxTokens(16000L)
        .system(SYSTEM_PROMPT)
        .messages(messages)
        .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.MEDIUM).build())
        .cacheControl(cache)
        .apply { tools.forEachIndexed { i, t -> addTool(if (i == tools.lastIndex) t.toBuilder().cacheControl(cache).build() else t) } }
        .build()
}

/** Acumula los eventos de una vuelta y avisa cada fragmento de texto a medida que llega. */
internal fun collectRound(events: Iterable<RawMessageStreamEvent>, onText: (String) -> Unit): Message {
    val acc = MessageAccumulator.create()
    for (event in events) {
        acc.accumulate(event)
        event.contentBlockDelta().flatMap { it.delta().text() }.ifPresent { onText(it.text()) }
    }
    return acc.message()
}

/** Ante un error a mitad de vuelta, el texto parcial queda como mensaje de Jarvis, debajo la nota de error. */
internal fun itemsOnError(shown: List<ChatItem>, partial: String, e: Throwable): List<ChatItem> =
    shown + listOfNotNull(partial.takeIf { it.isNotBlank() }?.let { ChatItem.Assistant(it) }) + ChatItem.ErrorNote(userMessageFor(e))

data class ChatTurn(val history: List<MessageParam>, val items: List<ChatItem>)

open class ChatEngine(
    private val clientFactory: suspend () -> AnthropicClient?,
    private val tools: ChatTools,
    private val settings: SettingsStore,
    private val clock: () -> ZonedDateTime,
    private val recorder: UsageRecorder = UsageRecorder { _, _, _ -> },
) {
    open suspend fun send(history: List<MessageParam>, userText: String, onText: (String) -> Unit = {}): ChatTurn {
        val client = withContext(Dispatchers.IO) { clientFactory() } ?: throw MissingApiKeyException()
        val items = mutableListOf<ChatItem>()
        var partial = StringBuilder() // texto de la vuelta en curso
        var emitted = false // ya se envió texto en este turno
        try {
            val now = clock()
            val model = settings.settings.first().model
            val messages = (history + MessageParam.ofUser(userTurnText(now, userText))).toMutableList()
            repeat(MAX_ROUNDS) {
                val params = buildChatParams(model, messages, tools.definitions)
                partial = StringBuilder()
                val response = withContext(Dispatchers.IO) {
                    client.messages().createStreaming(params).use { stream ->
                        var firstDelta = true
                        collectRound(Iterable { stream.stream().iterator() }) {
                            if (firstDelta && emitted) onText("\n\n") // separa el texto de vueltas distintas
                            firstDelta = false
                            emitted = true
                            partial.append(it); onText(it)
                        }
                    }
                }
                try { recorder.record(UsageKind.CHAT, model, tokensOf(response.usage())) } catch (e: Throwable) { e.rethrowFatal() }
                partial = StringBuilder() // ya está en los ítems
                val stop = response.stopReason().orElse(null)
                response.content().forEach { b -> b.text().ifPresent { if (it.text().isNotBlank()) items += ChatItem.Assistant(it.text()) } }
                val toolUses = response.content().mapNotNull { it.toolUse().orElse(null) }
                when {
                    stop == StopReason.TOOL_USE -> {
                        messages += response.toParam()
                        val results = toolUses.map { tu ->
                            val outcome = tools.dispatch(tu.name(), toJsonObject(tu._input()))
                            outcome.item?.let { items += it }
                            ContentBlockParam.ofToolResult(
                                ToolResultBlockParam.builder()
                                    .toolUseId(tu.id())
                                    .content(outcome.resultText)
                                    .isError(outcome.isError)
                                    .build(),
                            )
                        }
                        messages += MessageParam.ofUserOfContentBlockParams(results)
                    }
                    stop == StopReason.REFUSAL -> {
                        items += ChatItem.ErrorNote("Claude no pudo responder a eso.")
                        return ChatTurn(messages, items)
                    }
                    // Un tool_use sin su tool_result (max_tokens) haría fallar el siguiente pedido: no va al historial.
                    toolUses.isNotEmpty() -> {
                        items += ChatItem.ErrorNote(GENERIC_ERROR)
                        return ChatTurn(messages, items)
                    }
                    else -> return ChatTurn(withAssistant(messages, response), items)
                }
            }
            items += ChatItem.ErrorNote(GENERIC_ERROR) // se agotaron las vueltas
            return ChatTurn(messages, items)
        } catch (e: Throwable) {
            e.rethrowFatal()
            // Se conservan los ítems ya mostrados (p. ej. una regla ya guardada); el historial vuelve al de antes por si quedó un tool_use sin resultado.
            return ChatTurn(history, itemsOnError(items, partial.toString(), e))
        } finally {
            // close() libera sockets: en el hilo principal Android lanza NetworkOnMainThreadException.
            withContext(NonCancellable + Dispatchers.IO) { client.close() }
        }
    }

    private companion object {
        const val MAX_ROUNDS = 6
        const val GENERIC_ERROR = "Algo salió mal hablando con Claude."
    }
}
