package com.arturojorge.jarvis.week

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.google.AuthRequiredException
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WeekViewModelTest {
    private val zone = ZoneId.of("UTC")
    private val thursday = ZonedDateTime.of(2026, 12, 3, 10, 0, 0, 0, zone)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(repo: () -> List<CalendarEvent>) = WeekViewModel(
        object : CalendarRepository {
            override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime) = repo()
            override suspend fun createEvent(p: com.arturojorge.jarvis.chat.EventProposal) = error("no se usa")
        },
    ) { thursday }

    private fun ev(day: Int, hours: Long): CalendarEvent {
        val s = ZonedDateTime.of(2026, 12, day, 9, 0, 0, 0, zone)
        return CalendarEvent("$day", "E", false, s.toLocalDate(), s, s.plusHours(hours))
    }

    @Test fun week_starts_monday() {
        val s = vm { emptyList() }.state.value as WeekUiState.Ready
        assertEquals(LocalDate.of(2026, 11, 30), s.hours.keys.first())
        assertEquals(7, s.hours.size)
    }

    @Test fun total_is_sum_of_days() {
        val s = vm { listOf(ev(1, 2), ev(3, 3)) }.state.value as WeekUiState.Ready
        assertEquals(5.0, s.total, 0.0001)
    }

    @Test fun auth_required_maps_to_needs_google() {
        assertTrue(vm { throw AuthRequiredException(null) }.state.value is WeekUiState.NeedsGoogle)
    }

    @Test fun io_error_maps_to_error() {
        assertTrue(vm { throw IOException() }.state.value is WeekUiState.Error)
    }

    @Test fun today_selected_by_default() {
        val v = vm { emptyList() }
        assertEquals(LocalDate.of(2026, 12, 3), v.selectedDay.value)
    }

    @Test fun refresh_resets_selection_outside_loaded_week() {
        val v = vm { emptyList() }
        v.select(LocalDate.of(2026, 12, 9))
        v.refresh()
        assertEquals(LocalDate.of(2026, 12, 3), v.selectedDay.value)
    }

    @Test fun refresh_keeps_selection_inside_loaded_week() {
        val v = vm { emptyList() }
        v.select(LocalDate.of(2026, 12, 1))
        v.refresh()
        assertEquals(LocalDate.of(2026, 12, 1), v.selectedDay.value)
    }

    @Test fun linkage_error_maps_to_neutral_error() {
        val s = vm { throw LinkageError() }.state.value as WeekUiState.Error
        assertEquals("Algo salió mal. Intenta de nuevo.", s.message)
    }

    @Test fun select_changes_day() {
        val v = vm { emptyList() }
        v.select(LocalDate.of(2026, 12, 1))
        assertEquals(LocalDate.of(2026, 12, 1), v.selectedDay.value)
    }

    @Test fun list_events_range_is_monday_to_next_monday_on_sunday() {
        var range: Pair<ZonedDateTime, ZonedDateTime>? = null
        WeekViewModel(
            object : CalendarRepository {
                override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime): List<CalendarEvent> {
                    range = from to to
                    return emptyList()
                }
                override suspend fun createEvent(p: com.arturojorge.jarvis.chat.EventProposal) = error("no se usa")
            },
        ) { ZonedDateTime.of(2026, 12, 6, 23, 0, 0, 0, zone) }
        val monday = ZonedDateTime.of(2026, 11, 30, 0, 0, 0, 0, zone)
        assertEquals(monday, range!!.first)
        assertEquals(monday.plusDays(7), range!!.second)
    }
}
