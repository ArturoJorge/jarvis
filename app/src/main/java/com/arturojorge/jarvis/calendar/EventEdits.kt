package com.arturojorge.jarvis.calendar

import com.arturojorge.jarvis.chat.EventChangeProposal
import com.arturojorge.jarvis.chat.EventDeleteProposal
import com.arturojorge.jarvis.chat.EventProposal
import com.arturojorge.jarvis.chat.EventRef
import com.arturojorge.jarvis.chat.firstOccurrence
import com.arturojorge.jarvis.google.GoogleHttpException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Lo mínimo de la API de eventos que necesitan los cambios y borrados. */
interface EventsApi {
    /** `null` si la serie ya no existe. */
    suspend fun series(id: String): SeriesInfo?
    suspend fun patch(id: String, body: String)
    suspend fun delete(id: String)
    suspend fun create(body: String)
}

/** Cuerpo del PATCH con solo lo que cambia respecto de [target]; inicio y fin van con zona, que Calendar exige en series. */
fun patchBody(target: EventRef, p: EventProposal, zone: ZoneId): String = buildJsonObject {
    if (p.title != target.title) put("summary", p.title)
    // Sin cambio de horario no se reescriben inicio y fin (un evento de varios días quedaría de uno).
    if (p.allDay == target.allDay && p.date == target.date && p.start == target.start && p.end == target.end) return@buildJsonObject
    // Se anula el campo que no se usa para poder pasar de evento con hora a día completo y viceversa.
    if (p.allDay) {
        putJsonObject("start") { put("date", p.date.toString()); put("dateTime", JsonNull); put("timeZone", zone.id) }
        putJsonObject("end") { put("date", p.date.plusDays(1).toString()); put("dateTime", JsonNull); put("timeZone", zone.id) }
    } else {
        fun at(t: LocalTime?) = p.date.atTime(t).atZone(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        putJsonObject("start") { put("dateTime", at(p.start)); put("date", JsonNull); put("timeZone", zone.id) }
        putJsonObject("end") { put("dateTime", at(p.end)); put("date", JsonNull); put("timeZone", zone.id) }
    }
}.toString()

/** PATCH reemplaza la lista entera: se manda completa para no perder EXDATE/RDATE. */
fun recurrenceBody(recurrence: List<String>): String = buildJsonObject { putJsonArray("recurrence") { recurrence.forEach { add(JsonPrimitive(it)) } } }.toString()

/**
 * La lista de la serie con solo su RRULE cortada para terminar ayer, o `null` si cortarla la alargaría hacia el pasado
 * (termina por `COUNT` o su `UNTIL` ya es ayer o antes).
 */
private fun cutAtYesterday(s: SeriesInfo, today: LocalDate, zone: ZoneId): String? {
    val yesterday = today.minusDays(1)
    if (ruleHasCount(s.rule) || ruleUntil(s.rule, zone)?.let { it <= yesterday } == true) return null
    return recurrenceBody(s.recurrence.map { if (it == s.rule) truncatedRule(s.rule, yesterday, s.allDay, zone) else it })
}

/** La serie releída al confirmar; si ya no está, 410 para que la UI diga que no existe. */
private suspend fun freshSeries(api: EventsApi, id: String) = api.series(id) ?: throw GoogleHttpException(410)

suspend fun applyChange(api: EventsApi, p: EventChangeProposal, today: LocalDate, zone: ZoneId) {
    val seriesId = p.target.seriesId
    if (seriesId == null) return api.patch(p.target.eventId, patchBody(p.target, p.updated, zone))
    val s = freshSeries(api, seriesId)
    // La serie entera es futura: se cambia la maestra conservando su fecha de inicio.
    if (s.firstDate >= today) return api.patch(seriesId, patchBody(p.target.copy(date = s.firstDate), p.updated.copy(date = s.firstDate), zone))
    val repeat = requireNotNull(p.updated.repeat) { "cambio de serie sin días" }
    // Sin fechas desde hoy que cambiar: para el usuario, el evento ya no existe.
    val cut = cutAtYesterday(s, today, zone) ?: throw GoogleHttpException(410)
    api.patch(seriesId, cut)
    val first = firstOccurrence(today, repeat.days)
    if (first > repeat.until) return // No quedan fechas desde hoy: basta con el corte.
    try {
        api.create(eventRequestBody(p.updated.copy(date = first), zone))
    } catch (e: Throwable) {
        // Se restaura la regla aunque la corrutina se esté cancelando; el error que vale es el original.
        try { withContext(NonCancellable) { api.patch(seriesId, recurrenceBody(s.recurrence)) } } catch (_: Exception) {}
        throw e
    }
}

suspend fun applyDelete(api: EventsApi, p: EventDeleteProposal, today: LocalDate, zone: ZoneId) {
    val seriesId = p.target.seriesId ?: return api.delete(p.target.eventId)
    val s = freshSeries(api, seriesId)
    // Las fechas pasadas nunca se tocan: una serie que ya empezó solo se acorta hasta ayer.
    if (s.firstDate >= today) api.delete(seriesId)
    else cutAtYesterday(s, today, zone)?.let { api.patch(seriesId, it) } // null: no quedan fechas desde hoy, nada que borrar
}
