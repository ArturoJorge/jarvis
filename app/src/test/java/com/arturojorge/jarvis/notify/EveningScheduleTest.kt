package com.arturojorge.jarvis.notify

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.tomorrow.tomorrowWindow
import java.io.IOException
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Test
import org.junit.Assert.assertEquals

class EveningScheduleTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private fun at(h: Int, m: Int = 0) = ZonedDateTime.of(2026, 11, 30, h, m, 0, 0, zone)
    private val twenty = LocalTime.of(20, 0)

    @Test fun delay_same_day() = assertEquals(Duration.ofHours(2), delayUntilNext(at(18), twenty))
    @Test fun delay_next_day_when_passed() = assertEquals(Duration.ofMinutes(23 * 60 + 30), delayUntilNext(at(20, 30), twenty))
    @Test fun delay_exactly_at_time_is_next_day() = assertEquals(Duration.ofHours(24), delayUntilNext(at(20), twenty))

    private val window = tomorrowWindow(at(20), LocalTime.of(5, 0))

    @Test fun auth_failure_gives_reconnect() =
        assertEquals(EveningMessage.ReconnectGoogle, eveningMessage(Result.failure(AuthRequiredException(null)), window, Duration.ofMinutes(60)))

    @Test fun io_failure_gives_failed() =
        assertEquals(EveningMessage.Failed, eveningMessage(Result.failure(IOException("x")), window, Duration.ofMinutes(60)))

    @Test fun events_give_alarm_message() {
        val start = window.from.plusHours(4) // 09:00 on Dec 1
        val e = CalendarEvent("1", "Reunión", false, start.toLocalDate(), start, start.plusHours(1))
        assertEquals(
            EveningMessage.Alarm("Reunión", LocalTime.of(9, 0), LocalTime.of(8, 0)),
            eveningMessage(Result.success(listOf(e)), window, Duration.ofMinutes(60)),
        )
    }

    @Test fun no_events_gives_free() =
        assertEquals(EveningMessage.Free, eveningMessage(Result.success(emptyList()), window, Duration.ofMinutes(60)))
}
