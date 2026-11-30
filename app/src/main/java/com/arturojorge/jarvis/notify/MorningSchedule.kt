package com.arturojorge.jarvis.notify

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.tomorrow.DayWindow
import java.time.LocalTime
import java.time.ZonedDateTime

sealed interface MorningMessage {
    data class Agenda(val events: List<CalendarEvent>) : MorningMessage
    data object Empty : MorningMessage
    data object ReconnectGoogle : MorningMessage
    data object Failed : MorningMessage
}

/** Hoy de [dayStart] a [dayStart] de mañana: el aviso se dispara a dayStart, así que el día es siempre hoy. */
fun todayWindow(now: ZonedDateTime, dayStart: LocalTime): DayWindow {
    val day = now.toLocalDate()
    return DayWindow(day, day.atTime(dayStart).atZone(now.zone), day.plusDays(1).atTime(dayStart).atZone(now.zone))
}

fun morningMessage(result: Result<List<CalendarEvent>>): MorningMessage {
    val events = result.getOrElse {
        return if (it is AuthRequiredException) MorningMessage.ReconnectGoogle else MorningMessage.Failed
    }
    if (events.isEmpty()) return MorningMessage.Empty
    return MorningMessage.Agenda(events.sortedWith(compareBy({ !it.allDay }, { it.start })))
}
