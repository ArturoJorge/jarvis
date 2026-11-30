package com.arturojorge.jarvis.calendar

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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
