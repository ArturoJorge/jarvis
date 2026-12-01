package com.arturojorge.jarvis.chat

import com.anthropic.core.JsonValue
import com.anthropic.models.messages.Tool
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class ToolOutcome(val resultText: String, val isError: Boolean, val item: ChatItem?)

class ChatTools(
    private val calendar: CalendarRepository,
    private val rules: UrgencyRulesStore,
    private val zone: ZoneId,
) {
    val definitions: List<Tool> = listOf(
        tool(
            "list_events", "Lee los eventos del calendario del usuario entre dos fechas (ambas incluidas).",
            mapOf("desde" to str("Fecha inicial, yyyy-MM-dd"), "hasta" to str("Fecha final, yyyy-MM-dd")),
            listOf("desde", "hasta"),
        ),
        tool(
            "propose_event",
            "Propone un evento suelto o una serie semanal. NO lo crea: la app muestra una tarjeta y el usuario lo confirma.",
            mapOf(
                "titulo" to str("Título del evento"),
                "todo_el_dia" to mapOf("type" to "boolean", "description" to "true si es de día completo"),
                "fecha" to str("Fecha, yyyy-MM-dd"),
                "inicio" to str("Hora de inicio, HH:mm (obligatoria si no es de día completo)"),
                "fin" to str("Hora de fin, HH:mm (opcional; por defecto inicio + 1 h)"),
                "descripcion" to str("Descripción opcional"),
                "dias" to mapOf(
                    "type" to "array",
                    "items" to mapOf("type" to "string", "enum" to DAY_NAMES),
                    "description" to "Días de la semana en que se repite (solo para series semanales)",
                ),
                "hasta" to str("Último día de la serie, yyyy-MM-dd (obligatorio si hay dias)"),
            ),
            listOf("titulo", "todo_el_dia", "fecha"),
        ),
        tool(
            "propose_task",
            "Propone una tarea (entrega) con fecha. NO la crea: la app muestra una tarjeta y el usuario la confirma.",
            mapOf(
                "titulo" to str("Título de la tarea"),
                "fecha" to str("Fecha de entrega, yyyy-MM-dd"),
                "notas" to str("Notas opcionales"),
            ),
            listOf("titulo", "fecha"),
        ),
        tool(
            "save_mail_preference", "Guarda una regla sobre qué mails son (o no) urgentes para el usuario.",
            mapOf("regla" to str("La regla, en palabras del usuario")),
            listOf("regla"),
        ),
    )

    suspend fun dispatch(name: String, input: JsonObject): ToolOutcome = when (name) {
        "list_events" -> listEvents(input)
        "propose_event" -> parseEventProposal(input).fold(
            { ToolOutcome("Propuesta mostrada al usuario; esperando su confirmación.", false, ChatItem.ProposalCard(it, CardStatus.PENDING)) },
            { ToolOutcome(it.message ?: "Propuesta inválida.", true, null) },
        )
        "propose_task" -> parseTaskProposal(input).fold(
            { ToolOutcome("Propuesta mostrada al usuario; esperando su confirmación.", false, ChatItem.ProposalCard(it, CardStatus.PENDING)) },
            { ToolOutcome(it.message ?: "Propuesta inválida.", true, null) },
        )
        "save_mail_preference" -> {
            val rule = (input["regla"] as? JsonPrimitive)?.content?.trim().orEmpty()
            if (rule.isEmpty()) {
                ToolOutcome("regla no puede estar vacía", true, null)
            } else {
                val added = rules.add(rule)
                if (added == null) ToolOutcome("Esa regla ya existía.", false, null)
                else ToolOutcome("Regla guardada.", false, ChatItem.RuleSaved(added))
            }
        }
        else -> ToolOutcome("Herramienta desconocida: $name", true, null)
    }

    private suspend fun listEvents(input: JsonObject): ToolOutcome {
        fun date(k: String) = (input[k] as? JsonPrimitive)?.content?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val from = date("desde") ?: return ToolOutcome("desde inválido; usa yyyy-MM-dd", true, null)
        val to = date("hasta") ?: return ToolOutcome("hasta inválido; usa yyyy-MM-dd", true, null)
        return try {
            val events = calendar.listEvents(from.atStartOfDay(zone), to.plusDays(1).atStartOfDay(zone))
            val text = events.joinToString("\n") { e ->
                val time = if (e.allDay) "todo el día" else "${e.start?.format(HHMM)}-${e.end?.format(HHMM).orEmpty()}"
                "${e.date} (${e.date.format(DAY)}) $time ${e.title}"
            }
            ToolOutcome(text.ifEmpty { "Sin eventos." }, false, null)
        } catch (e: AuthRequiredException) {
            ToolOutcome(RECONNECT, true, ChatItem.ErrorNote(RECONNECT))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ToolOutcome("No se pudo leer el calendario.", true, null)
        }
    }

    private companion object {
        const val RECONNECT = "Reconecta Google en Ajustes."
        val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", Locale("es"))

        fun str(description: String) = mapOf("type" to "string", "description" to description)

        fun tool(name: String, description: String, props: Map<String, Map<String, Any>>, required: List<String>) =
            Tool.builder()
                .name(name)
                .description(description)
                .strict(true)
                .inputSchema(
                    Tool.InputSchema.builder()
                        .properties(
                            Tool.InputSchema.Properties.builder()
                                .putAllAdditionalProperties(props.mapValues { JsonValue.from(it.value) })
                                .build(),
                        )
                        .required(required)
                        .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                        .build(),
                )
                .build()
    }
}
