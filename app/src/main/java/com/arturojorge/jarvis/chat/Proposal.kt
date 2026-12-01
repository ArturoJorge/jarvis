package com.arturojorge.jarvis.chat

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

sealed interface Proposal

data class EventProposal(
    val title: String,
    val allDay: Boolean,
    val date: LocalDate,
    val start: LocalTime?,
    val end: LocalTime?,
    val description: String?,
    val repeat: Repeat? = null,
) : Proposal

/** Lo que el usuario ve hoy de un evento, para el texto de la tarjeta de cambio o borrado. */
data class EventRef(
    val eventId: String,
    val seriesId: String?,
    val title: String,
    val allDay: Boolean,
    val date: LocalDate,
    val start: LocalTime?,
    val end: LocalTime?,
)

/** [fromToday]: el evento es parte de una serie y el cambio vale desde hoy. */
data class EventChangeProposal(val target: EventRef, val updated: EventProposal, val fromToday: Boolean) : Proposal

data class EventDeleteProposal(val target: EventRef, val fromToday: Boolean) : Proposal

val shortDay: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d/M", Locale.forLanguageTag("es"))

private fun whenText(allDay: Boolean, date: LocalDate, start: LocalTime?, end: LocalTime?) =
    if (allDay) "${date.format(shortDay)} · Todo el día" else "${date.format(shortDay)} · $start–$end"

private fun EventRef.whenText() = whenText(allDay, date, start, end)

private fun seriesPrefix(fromToday: Boolean) = if (fromToday) "Desde hoy: " else ""

fun changeSummary(p: EventChangeProposal): String {
    val u = p.updated
    return "${seriesPrefix(p.fromToday)}Cambiar: ${p.target.title} · ${p.target.whenText()} → ${whenText(u.allDay, u.date, u.start, u.end)}"
}

fun deleteSummary(p: EventDeleteProposal) =
    if (p.fromToday) "Borrar la serie desde hoy: ${p.target.title} · ${p.target.whenText()} (todas las fechas siguientes)"
    else "Borrar: ${p.target.title} · ${p.target.whenText()}"

/** Tarea (entrega) de Google Tasks; Tasks solo guarda la fecha. */
data class TaskProposal(val title: String, val due: LocalDate, val notes: String?) : Proposal

/** Serie semanal: los días elegidos, hasta [until] inclusive. */
data class Repeat(val days: Set<DayOfWeek>, val until: LocalDate)

/** SAVING: Confirmar en curso; la tarjeta no acepta más acciones. */
enum class CardStatus { PENDING, SAVING, CONFIRMED, DISCARDED }

sealed interface ChatItem {
    data class User(val text: String) : ChatItem
    data class Assistant(val text: String) : ChatItem
    data class ProposalCard(val proposal: Proposal, val status: CardStatus) : ChatItem
    data class RuleSaved(val rule: String) : ChatItem
    data class ErrorNote(val text: String) : ChatItem
}

fun parseTaskProposal(input: JsonObject): Result<TaskProposal> = runCatching {
    fun str(k: String) = (input[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    val title = str("titulo") ?: error("titulo no puede estar vacío")
    val due = str("fecha")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: error("fecha inválida; usa yyyy-MM-dd")
    TaskProposal(title, due, str("notas"))
}

fun parseEventProposal(input: JsonObject): Result<EventProposal> = runCatching {
    fun str(k: String) = (input[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    fun time(k: String) = str(k)?.let { runCatching { LocalTime.parse(it) }.getOrNull() ?: error("$k inválido; usa HH:mm") }

    val title = str("titulo") ?: error("titulo no puede estar vacío")
    val allDay = (input["todo_el_dia"] as? JsonPrimitive)?.booleanOrNull ?: error("falta todo_el_dia")
    val date = str("fecha")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: error("fecha inválida; usa yyyy-MM-dd")
    val description = str("descripcion")
    val repeat = parseRepeat(input)
    // La serie arranca en el primer día elegido: si no, Calendar sumaría una clase suelta en `fecha`.
    val first = repeat?.let { firstOccurrence(date, it.days) } ?: date
    if (repeat != null && repeat.until < first) error("hasta debe ser igual o posterior a la primera clase")
    if (allDay) return@runCatching EventProposal(title, true, first, null, null, description, repeat)

    val start = time("inicio") ?: error("falta inicio en un evento con hora")
    // inicio + 1h no puede pasar de medianoche: EventProposal no representa eventos de dos días.
    val end = time("fin") ?: start.plusHours(1).takeIf { it > start } ?: LocalTime.of(23, 59)
    if (end <= start) error("fin debe ser posterior a inicio")
    EventProposal(title, false, first, start, end, description, repeat)
}

/** Nombres que acepta la herramienta (sin tildes), en orden de lunes a domingo. */
val DAY_NAMES = listOf("lunes", "martes", "miercoles", "jueves", "viernes", "sabado", "domingo")
private val LABEL_NAMES = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábados", "domingos")

fun dayName(d: DayOfWeek) = DAY_NAMES[d.value - 1]

private fun parseRepeat(input: JsonObject): Repeat? {
    val days = input["dias"] as? JsonArray
    val until = (input["hasta"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    if (days == null && until == null) return null
    if (days == null || until == null) error("una repetición necesita dias y hasta")
    if (days.isEmpty()) error("dias no puede estar vacío")
    val set = days.map { el ->
        val raw = (el as? JsonPrimitive)?.content.orEmpty()
        val key = Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
        DAY_NAMES.indexOf(key).takeIf { it >= 0 }?.let { DayOfWeek.of(it + 1) } ?: error("dia inválido: $raw")
    }.toSet()
    val untilDate = runCatching { LocalDate.parse(until) }.getOrNull() ?: error("hasta inválido; usa yyyy-MM-dd")
    return Repeat(set, untilDate)
}

fun firstOccurrence(from: LocalDate, days: Set<DayOfWeek>): LocalDate =
    days.minOf { from.with(TemporalAdjusters.nextOrSame(it)) }

private val ICAL_DAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")

/** Regla iCalendar. Con hora, UNTIL va en UTC y cubre todo el día de fin en [zone]. */
fun recurrenceRule(r: Repeat, allDay: Boolean, zone: ZoneId): String {
    val byDay = r.days.sorted().joinToString(",") { ICAL_DAYS[it.value - 1] }
    val until = if (allDay) {
        r.until.format(DateTimeFormatter.BASIC_ISO_DATE)
    } else {
        r.until.atTime(23, 59, 59).atZone(zone).withZoneSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"))
    }
    return "RRULE:FREQ=WEEKLY;BYDAY=$byDay;UNTIL=$until"
}

fun repeatLabel(days: Set<DayOfWeek>): String {
    val names = days.sorted().map { LABEL_NAMES[it.value - 1] }
    val list = if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + " y " + names.last()
    return "Todos los $list"
}
