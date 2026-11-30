package com.arturojorge.jarvis.notify

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.tomorrow.AlarmSuggestion
import com.arturojorge.jarvis.tomorrow.DayWindow
import com.arturojorge.jarvis.tomorrow.suggestAlarm
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

sealed interface EveningMessage {
    /** [start] es la hora del primer evento; [alarmAt] la alarma sugerida. */
    data class Alarm(val title: String, val start: LocalTime, val alarmAt: LocalTime) : EveningMessage
    data object Free : EveningMessage
    data object ReconnectGoogle : EveningMessage
    data object Failed : EveningMessage
}

fun delayUntilNext(now: ZonedDateTime, at: LocalTime): Duration {
    var next = now.toLocalDate().atTime(at).atZone(now.zone)
    if (!next.isAfter(now)) next = now.toLocalDate().plusDays(1).atTime(at).atZone(now.zone)
    return Duration.between(now, next)
}

fun eveningMessage(result: Result<List<CalendarEvent>>, window: DayWindow, prep: Duration): EveningMessage {
    val events = result.getOrElse {
        return if (it is AuthRequiredException) EveningMessage.ReconnectGoogle else EveningMessage.Failed
    }
    return when (val s = suggestAlarm(events, window, prep)) {
        AlarmSuggestion.NothingEarly -> EveningMessage.Free
        is AlarmSuggestion.Suggested ->
            EveningMessage.Alarm(s.first.title, s.first.start!!.toLocalTime(), s.alarmAt.toLocalTime())
    }
}
