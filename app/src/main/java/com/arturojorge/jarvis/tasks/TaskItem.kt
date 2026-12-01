package com.arturojorge.jarvis.tasks

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class TaskItem(val id: String, val title: String, val due: LocalDate)

/** Pendientes con fecha. Tasks guarda la fecha como medianoche UTC: se toma tal cual, sin convertir de zona. */
fun parseTasks(json: String): List<TaskItem> {
    val items = Json.parseToJsonElement(json).jsonObject["items"]?.jsonArray ?: return emptyList()
    return items.mapNotNull { it as? JsonObject }
        .filter { it["status"]?.jsonPrimitive?.content != "completed" && it["deleted"]?.jsonPrimitive?.booleanOrNull != true }
        .mapNotNull { o ->
            val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val due = o["due"]?.jsonPrimitive?.content?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
            TaskItem(id, o["title"]?.jsonPrimitive?.content?.ifBlank { null } ?: "(sin título)", due)
        }
}

/** Hasta el domingo de la semana de [today], atrasadas incluidas, por fecha. */
fun weekTasks(tasks: List<TaskItem>, today: LocalDate): List<TaskItem> {
    val sunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    return tasks.filter { it.due <= sunday }.sortedBy { it.due }
}

fun taskRequestBody(title: String, due: LocalDate, notes: String?): String = buildJsonObject {
    put("title", title)
    notes?.let { put("notes", it) }
    put("due", "${due}T00:00:00.000Z")
}.toString()
