package com.arturojorge.jarvis.tomorrow

import com.arturojorge.jarvis.calendar.CalendarEvent
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TomorrowTest {
    private fun z(s: String) = ZonedDateTime.parse(s)

    private fun timed(id: String, start: ZonedDateTime) =
        CalendarEvent(id, id, false, start.toLocalDate(), start, start.plusHours(1))

    private val six = LocalTime.of(6, 0)
    private val day = LocalDate.of(2026, 12, 3)
    private val window = tomorrowWindow(z("2026-12-02T21:00-03:00"), six)

    @Test fun window_at_2100_targets_next_day() {
        assertEquals(day, window.day)
        assertEquals(z("2026-12-03T06:00-03:00").toInstant(), window.from.toInstant())
        assertEquals(z("2026-12-04T06:00-03:00").toInstant(), window.to.toInstant())
    }

    @Test fun window_at_0530_targets_same_day() {
        assertEquals(day, tomorrowWindow(z("2026-12-03T05:30-03:00"), six).day)
    }

    @Test fun window_at_exactly_day_start_targets_next_day() {
        assertEquals(LocalDate.of(2026, 12, 4), tomorrowWindow(z("2026-12-03T06:00-03:00"), six).day)
    }

    @Test fun custom_day_start_is_respected() {
        val w = tomorrowWindow(z("2026-12-03T05:00-03:00"), LocalTime.of(4, 0))
        assertEquals(LocalDate.of(2026, 12, 4), w.day)
    }

    @Test fun alarm_is_first_timed_event_minus_prep() {
        val late = timed("late", z("2026-12-03T14:00-03:00"))
        val early = timed("early", z("2026-12-03T09:00-03:00"))
        val r = suggestAlarm(listOf(late, early), window, Duration.ofMinutes(75)) as AlarmSuggestion.Suggested
        assertEquals(early, r.first)
        assertEquals(z("2026-12-03T07:45-03:00").toInstant(), r.alarmAt.toInstant())
    }

    @Test fun all_day_events_are_ignored() {
        val e = CalendarEvent("a", "a", true, day, null, null)
        assertEquals(AlarmSuggestion.NothingEarly, suggestAlarm(listOf(e), window, Duration.ofMinutes(60)))
    }

    @Test fun event_before_day_start_is_ignored() {
        val night = timed("night", z("2026-12-03T00:30-03:00"))
        val dawn = timed("dawn", z("2026-12-03T05:30-03:00"))
        val ten = timed("ten", z("2026-12-03T10:00-03:00"))
        val r = suggestAlarm(listOf(night, dawn, ten), window, Duration.ofMinutes(60)) as AlarmSuggestion.Suggested
        assertEquals(ten, r.first)
        assertEquals(z("2026-12-03T09:00-03:00").toInstant(), r.alarmAt.toInstant())
    }

    @Test fun event_exactly_at_day_start_counts() {
        val e = timed("six", z("2026-12-03T06:00-03:00"))
        val r = suggestAlarm(listOf(e), window, Duration.ofMinutes(60)) as AlarmSuggestion.Suggested
        assertEquals(e, r.first)
    }

    @Test fun no_events_gives_nothing_early() {
        assertEquals(AlarmSuggestion.NothingEarly, suggestAlarm(emptyList(), window, Duration.ofMinutes(60)))
    }

    @Test fun dst_day_uses_wall_clock() {
        val madrid = ZoneId.of("Europe/Madrid")
        val w = tomorrowWindow(ZonedDateTime.of(2027, 3, 27, 21, 0, 0, 0, madrid), six)
        val nine = timed("nine", ZonedDateTime.of(2027, 3, 28, 9, 0, 0, 0, madrid))
        val r = suggestAlarm(listOf(nine), w, Duration.ofMinutes(60)) as AlarmSuggestion.Suggested
        assertEquals(LocalTime.of(8, 0), r.alarmAt.toLocalTime())
    }

    @Test fun home_mode_by_hour() {
        assertEquals(HomeMode.TOMORROW, homeMode(LocalTime.of(5, 59), LocalTime.of(6, 0))) // antes del inicio del día, "mañana" es hoy
        assertEquals(HomeMode.TODAY, homeMode(LocalTime.of(6, 0), LocalTime.of(6, 0)))
        assertEquals(HomeMode.TODAY, homeMode(LocalTime.of(16, 59), LocalTime.of(6, 0)))
        assertEquals(HomeMode.TOMORROW, homeMode(LocalTime.of(17, 0), LocalTime.of(6, 0)))
        assertEquals(HomeMode.TOMORROW, homeMode(LocalTime.of(23, 0), LocalTime.of(6, 0)))
    }

    private val utc = ZoneId.of("UTC")
    private fun timed(id: String, h: Int, hours: Long): CalendarEvent {
        val s = ZonedDateTime.of(2026, 12, 1, h, 0, 0, 0, utc)
        return CalendarEvent(id, id, false, s.toLocalDate(), s, s.plusHours(hours))
    }

    @Test fun remaining_today_drops_finished_keeps_current_and_all_day_first() {
        val now = ZonedDateTime.of(2026, 12, 1, 14, 30, 0, 0, utc)
        val allDay = CalendarEvent("feriado", "feriado", true, LocalDate.of(2026, 12, 1), null, null)
        val r = remainingToday(listOf(timed("tarde", 17, 1), timed("ahora", 14, 1), timed("hecho", 9, 2), allDay), now)
        assertEquals(listOf("feriado", "ahora", "tarde"), r.map { it.id })
        assertEquals(true, isHappeningNow(timed("ahora", 14, 1), now))
        assertEquals(false, isHappeningNow(timed("tarde", 17, 1), now))
    }

    @Test fun event_ending_exactly_now_is_finished() =
        assertEquals(emptyList<CalendarEvent>(), remainingToday(listOf(timed("x", 13, 1)), ZonedDateTime.of(2026, 12, 1, 14, 0, 0, 0, utc)))
}
