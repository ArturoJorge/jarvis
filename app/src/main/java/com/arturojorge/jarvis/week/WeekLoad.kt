package com.arturojorge.jarvis.week

import com.arturojorge.jarvis.calendar.CalendarEvent
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

fun hoursPerDay(events: List<CalendarEvent>, weekStart: LocalDate, zone: ZoneId): Map<LocalDate, Double> {
    val spans = events.filter { !it.allDay && it.start != null && it.end != null }
        .map { it.start!!.withZoneSameInstant(zone) to it.end!!.withZoneSameInstant(zone) }
    return (0L until 7L).associate { i ->
        val day = weekStart.plusDays(i)
        val from = day.atStartOfDay(zone)
        val to = day.plusDays(1).atStartOfDay(zone)
        // clip to the day, sort, then sweep merging overlaps
        var total = Duration.ZERO
        var cursor: ZonedDateTime = from
        spans.map { maxOf(it.first, from) to minOf(it.second, to) }
            .filter { it.first < it.second }
            .sortedBy { it.first }
            .forEach { (s, e) ->
                val st = maxOf(s, cursor)
                if (e > st) { total += Duration.between(st, e); cursor = e }
            }
        day to total.toMinutes() / 60.0
    }
}

fun eventsPerDay(events: List<CalendarEvent>, weekStart: LocalDate, zone: ZoneId): Map<LocalDate, List<CalendarEvent>> =
    (0L until 7L).associate { i ->
        val day = weekStart.plusDays(i)
        val from = day.atStartOfDay(zone)
        val to = day.plusDays(1).atStartOfDay(zone)
        day to events.filter {
            if (it.allDay) it.date == day
            else it.start != null && it.end != null && it.start < to && it.end > from
        }.sortedWith(compareBy({ !it.allDay }, { it.start }))
    }
