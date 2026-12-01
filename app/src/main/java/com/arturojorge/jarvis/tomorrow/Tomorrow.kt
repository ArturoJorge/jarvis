package com.arturojorge.jarvis.tomorrow

import com.arturojorge.jarvis.calendar.CalendarEvent
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

data class DayWindow(val day: LocalDate, val from: ZonedDateTime, val to: ZonedDateTime)

sealed interface AlarmSuggestion {
    data class Suggested(val first: CalendarEvent, val alarmAt: ZonedDateTime) : AlarmSuggestion
    data object NothingEarly : AlarmSuggestion
}

fun tomorrowWindow(now: ZonedDateTime, dayStart: LocalTime): DayWindow {
    val day = if (now.toLocalTime() < dayStart) now.toLocalDate() else now.toLocalDate().plusDays(1)
    return DayWindow(day, day.atTime(dayStart).atZone(now.zone), day.plusDays(1).atTime(dayStart).atZone(now.zone))
}

fun suggestAlarm(events: List<CalendarEvent>, window: DayWindow, prep: Duration): AlarmSuggestion {
    val first = events
        .filter { !it.allDay && it.start != null && !it.start.isBefore(window.from) && it.start.isBefore(window.to) }
        .minByOrNull { it.start!! }
        ?: return AlarmSuggestion.NothingEarly
    return AlarmSuggestion.Suggested(first, first.start!!.minus(prep))
}

/** El inicio muestra Hoy de día y Mañana desde el atardecer (y antes del inicio del día, cuando "mañana" ya es hoy). */
enum class HomeMode { TODAY, TOMORROW }

private val EVENING = LocalTime.of(17, 0)

fun homeMode(now: LocalTime, dayStart: LocalTime): HomeMode =
    if (now >= dayStart && now < EVENING) HomeMode.TODAY else HomeMode.TOMORROW

/** Lo que queda de hoy: los de día completo y los que todavía no terminaron, en ese orden. */
fun remainingToday(events: List<CalendarEvent>, now: ZonedDateTime): List<CalendarEvent> =
    events.filter { it.allDay || (it.end != null && it.end.isAfter(now)) }
        .sortedWith(compareBy({ !it.allDay }, { it.start }))

fun isHappeningNow(e: CalendarEvent, now: ZonedDateTime): Boolean =
    !e.allDay && e.start != null && e.end != null && !e.start.isAfter(now) && e.end.isAfter(now)
