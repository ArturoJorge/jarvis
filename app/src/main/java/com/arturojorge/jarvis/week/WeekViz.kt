package com.arturojorge.jarvis.week

import com.arturojorge.jarvis.calendar.CalendarEvent
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

fun overLimitDays(hours: Map<LocalDate, Double>, limit: Int): List<LocalDate> = hours.filter { it.value > limit }.keys.toList()

private val DAY_NAMES = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")

fun hoursLabel(h: Double): String = if (h % 1.0 == 0.0) "${h.toInt()} h" else String.format(Locale.forLanguageTag("es"), "%.1f h", h)

/** "23,5 h · el miércoles pasa tu límite". */
fun weekPhrase(total: Double, over: List<LocalDate>): String {
    if (total == 0.0) return "Semana libre"
    val days = over.map { "el " + DAY_NAMES[it.dayOfWeek.value - 1] }
    val tail = when (days.size) {
        0 -> "ningún día pasa tu límite"
        1 -> "${days[0]} pasa tu límite"
        else -> days.dropLast(1).joinToString(", ") + " y " + days.last() + " pasan tu límite"
    }
    return "${hoursLabel(total)} · $tail"
}

private val MAP_FROM = LocalTime.of(7, 0)
private val MAP_TO = LocalTime.of(22, 0)
private val MAP_MINUTES = Duration.between(MAP_FROM, MAP_TO).toMinutes().toFloat()

/** Bloques ocupados de [day] en el mapa, como fracciones de 7:00 (0) a 22:00 (1); los de día completo no ocupan horas. */
fun busyBlocks(events: List<CalendarEvent>, day: LocalDate, zone: ZoneId): List<Pair<Float, Float>> {
    val from = day.atTime(MAP_FROM).atZone(zone)
    val to = day.atTime(MAP_TO).atZone(zone)
    return events.filter { !it.allDay && it.start != null && it.end != null && it.start < to && it.end > from }
        .sortedBy { it.start }
        .map {
            val s = maxOf(it.start!!, from)
            val e = minOf(it.end!!, to)
            Duration.between(from, s).toMinutes() / MAP_MINUTES to Duration.between(from, e).toMinutes() / MAP_MINUTES
        }
}
