package com.arturojorge.jarvis.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

data class SeriesInfo(
    val rule: String,
    val firstDate: LocalDate,
    val allDay: Boolean,
    val start: LocalTime?,
    val end: LocalTime?,
    val title: String,
    /** Todas las líneas de `recurrence` (EXDATE, RDATE…); al reescribirla se conservan. */
    val recurrence: List<String> = listOf(rule),
)

private val ICAL_DAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
private val UTC_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

private fun parts(rule: String) = rule.removePrefix("RRULE:").split(";").filter { it.isNotEmpty() }
private fun part(rule: String, key: String) = parts(rule).firstOrNull { it.startsWith("$key=") }?.substringAfter('=')

/** Fecha local del `UNTIL` de la regla, o `null` si no tiene. */
fun ruleUntil(rule: String, zone: ZoneId): LocalDate? {
    val u = part(rule, "UNTIL") ?: return null
    return if (u.endsWith("Z")) {
        ZonedDateTime.parse(u, UTC_STAMP.withZone(ZoneOffset.UTC)).withZoneSameInstant(zone).toLocalDate()
    } else LocalDate.parse(u.take(8), DateTimeFormatter.BASIC_ISO_DATE)
}

/** La regla termina por cantidad (`COUNT`): Jarvis no sabe dónde cae su última fecha. */
fun ruleHasCount(rule: String) = part(rule, "COUNT") != null

/** Días de `BYDAY` si la regla es semanal; si no, `null`. */
fun ruleWeekdays(rule: String): Set<DayOfWeek>? {
    if (part(rule, "FREQ") != "WEEKLY") return null
    if ((part(rule, "INTERVAL") ?: "1") != "1") return null // cada 2+ semanas no se puede rearmar como semanal
    val days = part(rule, "BYDAY")?.split(",")?.map { d -> ICAL_DAYS.indexOf(d).takeIf { it >= 0 }?.let { DayOfWeek.of(it + 1) } } ?: return null
    // Un token no mapeable (ordinal como "1MO") hace la regla no semanal simple.
    return if (days.isEmpty() || days.any { it == null }) null else days.filterNotNull().toSet()
}

/** La regla cortada para que su última repetición sea [lastDay]: reemplaza o agrega `UNTIL` y quita `COUNT`. */
fun truncatedRule(rule: String, lastDay: LocalDate, allDay: Boolean, zone: ZoneId): String {
    val until = if (allDay) lastDay.format(DateTimeFormatter.BASIC_ISO_DATE)
    else lastDay.plusDays(1).atStartOfDay(zone).minusSeconds(1).withZoneSameInstant(ZoneOffset.UTC).format(UTC_STAMP)
    val kept = parts(rule).filter { !it.startsWith("COUNT=") }
    val out = if (kept.any { it.startsWith("UNTIL=") }) kept.map { if (it.startsWith("UNTIL=")) "UNTIL=$until" else it } else kept + "UNTIL=$until"
    return "RRULE:" + out.joinToString(";")
}
