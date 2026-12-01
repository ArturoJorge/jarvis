package com.arturojorge.jarvis.tomorrow

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.settings.SettingsStore
import com.arturojorge.jarvis.settings.inMemoryDataStore
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TomorrowViewModelTest {
    private val zone = ZoneId.of("UTC")
    private val now = ZonedDateTime.of(2026, 12, 1, 22, 0, 0, 0, zone)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val store = SettingsStore(inMemoryDataStore())

    private fun vm(clock: ZonedDateTime = now, repo: () -> List<CalendarEvent>) = TomorrowViewModel(
        object : CalendarRepository {
            override suspend fun getEvent(id: String): com.arturojorge.jarvis.calendar.CalendarEvent? = null
            override suspend fun getSeries(id: String): com.arturojorge.jarvis.calendar.SeriesInfo? = null
            override suspend fun changeEvent(p: com.arturojorge.jarvis.chat.EventChangeProposal) = error("no se usa")
            override suspend fun deleteEvent(p: com.arturojorge.jarvis.chat.EventDeleteProposal) = error("no se usa")
            override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime) = repo()
            override suspend fun createEvent(p: com.arturojorge.jarvis.chat.EventProposal) = error("no se usa")
        },
        store,
    ) { clock }

    @Test fun ready_state_contains_suggestion() {
        val start = ZonedDateTime.of(2026, 12, 2, 9, 0, 0, 0, zone)
        val e = CalendarEvent("1", "Clase", false, LocalDate.of(2026, 12, 2), start, start.plusHours(1))
        val s = vm { listOf(e) }.state.value as TomorrowUiState.Ready
        assertEquals(AlarmSuggestion.Suggested(e, start.minusHours(1)), s.suggestion)
    }

    @Test fun unexpected_error_maps_to_error() {
        assertEquals(
            TomorrowUiState.Error("No se pudo leer el calendario. Revisa tu conexión."),
            vm { throw IllegalStateException() }.state.value,
        )
    }

    @Test fun settings_change_recomputes() = runTest {
        val start = ZonedDateTime.of(2026, 12, 2, 9, 0, 0, 0, zone)
        val e = CalendarEvent("1", "Clase", false, LocalDate.of(2026, 12, 2), start, start.plusHours(1))
        val vm = vm { listOf(e) }
        store.update { it.copy(prepMinutes = 30) }
        val s = vm.state.value as TomorrowUiState.Ready
        assertEquals(AlarmSuggestion.Suggested(e, start.minusMinutes(30)), s.suggestion)
    }

    @Test fun auth_required_maps_to_needs_google() {
        assertTrue(vm { throw AuthRequiredException(null) }.state.value is TomorrowUiState.NeedsGoogle)
    }

    @Test fun network_error_maps_to_error_message() {
        assertEquals(
            TomorrowUiState.Error("No se pudo leer el calendario. Revisa tu conexión."),
            vm { throw IOException() }.state.value,
        )
    }

    @Test fun night_shows_tomorrow_with_busy_hours() {
        val start = ZonedDateTime.of(2026, 12, 2, 9, 0, 0, 0, zone)
        val e = CalendarEvent("1", "Clase", false, LocalDate.of(2026, 12, 2), start, start.plusHours(2))
        val s = vm { listOf(e) }.state.value as TomorrowUiState.Ready
        assertEquals(HomeMode.TOMORROW, s.mode)
        assertEquals(2.0, s.busyHours, 0.001)
    }

    @Test fun afternoon_shows_remaining_today_without_alarm() {
        val afternoon = ZonedDateTime.of(2026, 12, 1, 14, 30, 0, 0, zone)
        val done = CalendarEvent("hecho", "Hecho", false, LocalDate.of(2026, 12, 1), afternoon.minusHours(5), afternoon.minusHours(4))
        val later = CalendarEvent("luego", "Luego", false, LocalDate.of(2026, 12, 1), afternoon.plusHours(2), afternoon.plusHours(3))
        val s = vm(afternoon) { listOf(done, later) }.state.value as TomorrowUiState.Ready
        assertEquals(HomeMode.TODAY, s.mode)
        assertEquals(null, s.suggestion)
        assertEquals(listOf("luego"), s.events.map { it.id })
        assertEquals(LocalDate.of(2026, 12, 1), s.window.day)
        // La línea muestra el día completo, también lo que ya pasó.
        assertEquals(dayProfile(listOf(done, later), LocalDate.of(2026, 12, 1), zone), s.profile)
        assertEquals("Hoy: 2 eventos, de 9:30 a 17:30", s.lineDescription)
    }

    // Google devuelve todo lo que toca la ventana (de dayStart a dayStart): el día completo de mañana no es de hoy.
    @Test fun all_day_event_of_next_day_is_not_listed() {
        val afternoon = ZonedDateTime.of(2026, 12, 1, 14, 30, 0, 0, zone)
        val todayAllDay = CalendarEvent("hoy", "Feriado", true, LocalDate.of(2026, 12, 1), null, null)
        val tomorrowAllDay = CalendarEvent("manana", "Cumpleaños", true, LocalDate.of(2026, 12, 2), null, null)
        val s = vm(afternoon) { listOf(tomorrowAllDay, todayAllDay) }.state.value as TomorrowUiState.Ready
        assertEquals(listOf("hoy"), s.events.map { it.id })
    }

    @Test fun refresh_keeps_content_while_loading() {
        var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        val v = TomorrowViewModel(
            object : CalendarRepository {
                override suspend fun getEvent(id: String): com.arturojorge.jarvis.calendar.CalendarEvent? = null
                override suspend fun getSeries(id: String): com.arturojorge.jarvis.calendar.SeriesInfo? = null
                override suspend fun changeEvent(p: com.arturojorge.jarvis.chat.EventChangeProposal) = error("no se usa")
                override suspend fun deleteEvent(p: com.arturojorge.jarvis.chat.EventDeleteProposal) = error("no se usa")
                override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime): List<CalendarEvent> {
                    gate?.await()
                    return emptyList()
                }
                override suspend fun createEvent(p: com.arturojorge.jarvis.chat.EventProposal) = error("no se usa")
            },
            store,
        ) { now }
        gate = kotlinx.coroutines.CompletableDeferred()
        v.refresh()
        assertTrue(v.state.value is TomorrowUiState.Ready)
        assertEquals(true, v.refreshing.value)
        gate!!.complete(Unit)
        assertEquals(false, v.refreshing.value)
    }
}
