package com.arturojorge.jarvis.chat

import com.anthropic.core.JsonValue
import com.anthropic.models.messages.Tool
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.calendar.SeriesInfo
import com.arturojorge.jarvis.calendar.ruleHasCount
import com.arturojorge.jarvis.calendar.ruleUntil
import com.arturojorge.jarvis.calendar.ruleWeekdays
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

data class ToolOutcome(val resultText: String, val isError: Boolean, val item: ChatItem?)

class ChatTools(
    private val calendar: CalendarRepository,
    private val rules: UrgencyRulesStore,
    private val zone: ZoneId,
    private val today: () -> LocalDate = { LocalDate.now() },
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
            "propose_event_change",
            "Propone cambiar un evento existente (id de list_events). Solo manda lo que cambia. NO lo cambia: la app muestra una tarjeta y el usuario lo confirma.",
            mapOf(
                "id" to str("Id del evento, tal como lo mostró list_events"),
                "titulo" to str("Nuevo título"),
                "fecha" to str("Nueva fecha, yyyy-MM-dd (no en series)"),
                "inicio" to str("Nueva hora de inicio, HH:mm"),
                "fin" to str("Nueva hora de fin, HH:mm"),
                "todo_el_dia" to mapOf("type" to "boolean", "description" to "true si pasa a ser de día completo (no en series)"),
            ),
            listOf("id"),
        ),
        tool(
            "propose_event_delete",
            "Propone borrar un evento existente (id de list_events). NO lo borra: la app muestra una tarjeta y el usuario lo confirma.",
            mapOf("id" to str("Id del evento, tal como lo mostró list_events")),
            listOf("id"),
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
        "propose_event_change" -> proposeChange(input)
        "propose_event_delete" -> proposeDelete(input)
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
                "${e.date} (${e.date.format(DAY)}) $time ${e.title} [id: ${e.id}]"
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

    private class Found(val ref: EventRef, val series: SeriesInfo?, val multiDay: Boolean)

    /** El evento y su serie (si es una instancia), o el [ToolOutcome] de error si no se puede tocar. */
    private suspend fun find(input: JsonObject): Pair<Found?, ToolOutcome?> {
        val id = (input["id"] as? JsonPrimitive)?.content?.trim().orEmpty()
        val notFound = null to ToolOutcome("No encontré ese evento.", true, null)
        return try {
            val e = calendar.getEvent(id) ?: return notFound
            val series = e.seriesId?.let { calendar.getSeries(it) ?: return notFound }
            // Con COUNT no se sabe si quedan fechas, y cortarla a ayer podría alargarla hacia el pasado.
            if (series != null && ruleHasCount(series.rule)) {
                return null to ToolOutcome("No puedo editar esa serie desde Jarvis; hazlo en Google Calendar.", true, null)
            }
            if (series != null && ruleUntil(series.rule, zone)?.let { it < today() } == true) {
                return null to ToolOutcome("Esa serie ya terminó.", true, null)
            }
            val ref = EventRef(e.id, e.seriesId, e.title, e.allDay, e.date, e.start?.toLocalTime(), e.end?.toLocalTime())
            Found(ref, series, e.multiDay) to null
        } catch (e: AuthRequiredException) {
            null to ToolOutcome(RECONNECT, true, ChatItem.ErrorNote(RECONNECT))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null to ToolOutcome("No se pudo leer el calendario.", true, null)
        }
    }

    private fun card(p: Proposal) = ToolOutcome("Propuesta mostrada al usuario; esperando su confirmación.", false, ChatItem.ProposalCard(p, CardStatus.PENDING))

    private suspend fun proposeDelete(input: JsonObject): ToolOutcome {
        val (found, err) = find(input)
        return if (found == null) err!! else card(EventDeleteProposal(found.ref, found.series != null))
    }

    private suspend fun proposeChange(input: JsonObject): ToolOutcome {
        val (found, err) = find(input)
        if (found == null) return err!!
        val ref = found.ref
        val series = found.series
        fun str(k: String) = (input[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
        val allDay = (input["todo_el_dia"] as? JsonPrimitive)?.booleanOrNull ?: ref.allDay
        val date = str("fecha") ?: ref.date.toString()
        if (found.multiDay) {
            // Solo se renombra: EventProposal no representa varios días y una serie nueva quedaría de un día.
            fun differs(k: String, old: LocalTime?) = str(k)?.let { runCatching { LocalTime.parse(it) }.getOrNull() != old } == true
            if (series != null || date != ref.date.toString() || allDay != ref.allDay || differs("inicio", ref.start) || differs("fin", ref.end)) {
                return ToolOutcome("Ese evento dura varios días; cámbialo en Google Calendar.", true, null)
            }
            return card(EventChangeProposal(ref, EventProposal(str("titulo") ?: ref.title, ref.allDay, ref.date, ref.start, ref.end, null), false))
        }
        if (series != null) {
            if (date != ref.date.toString() || allDay != ref.allDay) {
                return ToolOutcome("En una serie solo puedo cambiar el título, la hora y la duración.", true, null)
            }
            if (ruleWeekdays(series.rule).isNullOrEmpty() || ruleUntil(series.rule, zone) == null) {
                return ToolOutcome("Solo puedo cambiar series semanales.", true, null)
            }
        }
        // Se arma una entrada completa y se valida con parseEventProposal (hora, fin > inicio).
        val start = str("inicio") ?: ref.start?.toString()
        val end = str("fin") ?: run {
            val s = ref.start
            val e = ref.end
            // Si solo cambia el inicio se conserva la duración; si se pasa de medianoche, rige el valor por defecto.
            if (s != null && e != null && str("inicio") != null) {
                runCatching { LocalTime.parse(str("inicio")).plus(Duration.between(s, e)) }.getOrNull()?.toString()
            } else ref.end?.toString()
        }
        val merged = buildMap<String, JsonElement> {
            put("titulo", JsonPrimitive(str("titulo") ?: ref.title))
            put("todo_el_dia", JsonPrimitive(allDay))
            put("fecha", JsonPrimitive(date))
            if (!allDay) {
                start?.let { put("inicio", JsonPrimitive(it)) }
                end?.let { put("fin", JsonPrimitive(it)) }
            }
            if (series != null) {
                put("dias", JsonArray(ruleWeekdays(series.rule)!!.map { JsonPrimitive(dayName(it)) }))
                put("hasta", JsonPrimitive(ruleUntil(series.rule, zone)!!.toString()))
            }
        }
        return parseEventProposal(JsonObject(merged)).fold(
            { card(EventChangeProposal(ref, it, series != null)) },
            { ToolOutcome(it.message ?: "Propuesta inválida.", true, null) },
        )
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
