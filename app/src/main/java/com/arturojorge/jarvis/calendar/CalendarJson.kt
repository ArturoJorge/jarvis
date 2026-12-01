package com.arturojorge.jarvis.calendar

import com.arturojorge.jarvis.chat.EventProposal
import com.arturojorge.jarvis.chat.recurrenceRule
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

fun parseEvents(json: String, zone: ZoneId): List<CalendarEvent> {
    val items = Json.parseToJsonElement(json).jsonObject["items"]?.jsonArray ?: return emptyList()
    return items.mapNotNull { it as? JsonObject }
        .filter { it["status"]?.jsonPrimitive?.content != "cancelled" }
        .mapNotNull { o ->
            val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val start = o["start"] as? JsonObject ?: return@mapNotNull null
            val end = o["end"] as? JsonObject
            val title = o["summary"]?.jsonPrimitive?.content ?: "(sin título)"
            val startDate = start["date"]?.jsonPrimitive?.content
            if (startDate != null) {
                CalendarEvent(id, title, true, LocalDate.parse(startDate), null, null)
            } else {
                val s = zoned(start, zone) ?: return@mapNotNull null
                CalendarEvent(id, title, false, s.toLocalDate(), s, end?.let { zoned(it, zone) })
            }
        }
}

private fun zoned(o: JsonObject, zone: ZoneId): ZonedDateTime? =
    o["dateTime"]?.jsonPrimitive?.content?.let { java.time.OffsetDateTime.parse(it).atZoneSameInstant(zone) }

/** Cuerpo del POST de Calendar para crear [p]; con repetición agrega la regla en `recurrence`. */
fun eventRequestBody(p: EventProposal, zone: ZoneId): String = buildJsonObject {
    put("summary", p.title)
    p.description?.let { put("description", it) }
    if (p.allDay) {
        // Calendar exige timeZone en eventos recurrentes, también los de día completo.
        val tz = p.repeat?.let { zone.id }
        putJsonObject("start") { put("date", p.date.toString()); tz?.let { put("timeZone", it) } }
        putJsonObject("end") { put("date", p.date.plusDays(1).toString()); tz?.let { put("timeZone", it) } }
    } else {
        fun at(t: LocalTime?) = p.date.atTime(t).atZone(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        putJsonObject("start") { put("dateTime", at(p.start)); put("timeZone", zone.id) }
        putJsonObject("end") { put("dateTime", at(p.end)); put("timeZone", zone.id) }
    }
    p.repeat?.let { r -> putJsonArray("recurrence") { add(JsonPrimitive(recurrenceRule(r, p.allDay, zone))) } }
}.toString()
