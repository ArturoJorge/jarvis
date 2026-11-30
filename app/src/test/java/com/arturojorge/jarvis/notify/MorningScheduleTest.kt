package com.arturojorge.jarvis.notify

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.google.AuthRequiredException
import java.io.IOException
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class MorningScheduleTest {
    private val z = ZoneOffset.ofHours(-3)

    @Test fun today_window_from_day_start() {
        val w = todayWindow(ZonedDateTime.of(2026, 12, 3, 6, 0, 0, 0, z), LocalTime.of(6, 0))
        assertEquals(ZonedDateTime.of(2026, 12, 3, 6, 0, 0, 0, z), w.from)
        assertEquals(ZonedDateTime.of(2026, 12, 4, 6, 0, 0, 0, z), w.to)
    }

    private fun ev(id: String, allDay: Boolean, h: Int?) = ZonedDateTime.of(2026, 12, 3, h ?: 0, 0, 0, 0, z).let {
        CalendarEvent(id, id, allDay, it.toLocalDate(), if (allDay) null else it, if (allDay) null else it.plusHours(1))
    }

    @Test fun morning_sorts_all_day_first_then_time() {
        val m = morningMessage(Result.success(listOf(ev("b", false, 10), ev("a", false, 8), ev("d", true, null))))
        assertEquals(listOf("d", "a", "b"), (m as MorningMessage.Agenda).events.map { it.id })
    }

    @Test fun morning_empty_when_no_events() = assertEquals(MorningMessage.Empty, morningMessage(Result.success(emptyList())))
    @Test fun morning_auth_failure_gives_reconnect() =
        assertEquals(MorningMessage.ReconnectGoogle, morningMessage(Result.failure(AuthRequiredException(null))))
    @Test fun morning_io_failure_gives_failed() = assertEquals(MorningMessage.Failed, morningMessage(Result.failure(IOException("x"))))
}
