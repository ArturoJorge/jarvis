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
