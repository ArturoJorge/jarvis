package com.arturojorge.jarvis.chat

import java.time.LocalDate
import java.time.LocalTime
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
) : Proposal

/** SAVING: Confirmar en curso; la tarjeta no acepta más acciones. */
enum class CardStatus { PENDING, SAVING, CONFIRMED, DISCARDED }

sealed interface ChatItem {
    data class User(val text: String) : ChatItem
    data class Assistant(val text: String) : ChatItem
    data class ProposalCard(val proposal: EventProposal, val status: CardStatus) : ChatItem
    data class RuleSaved(val rule: String) : ChatItem
    data class ErrorNote(val text: String) : ChatItem
}

fun parseEventProposal(input: JsonObject): Result<EventProposal> = runCatching {
    fun str(k: String) = (input[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
    fun time(k: String) = str(k)?.let { runCatching { LocalTime.parse(it) }.getOrNull() ?: error("$k inválido; usa HH:mm") }

    val title = str("titulo") ?: error("titulo no puede estar vacío")
    val allDay = (input["todo_el_dia"] as? JsonPrimitive)?.booleanOrNull ?: error("falta todo_el_dia")
    val date = str("fecha")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: error("fecha inválida; usa yyyy-MM-dd")
    val description = str("descripcion")
    if (allDay) return@runCatching EventProposal(title, true, date, null, null, description)

    val start = time("inicio") ?: error("falta inicio en un evento con hora")
    // inicio + 1h no puede pasar de medianoche: EventProposal no representa eventos de dos días.
    val end = time("fin") ?: start.plusHours(1).takeIf { it > start } ?: LocalTime.of(23, 59)
    if (end <= start) error("fin debe ser posterior a inicio")
    EventProposal(title, false, date, start, end, description)
}
