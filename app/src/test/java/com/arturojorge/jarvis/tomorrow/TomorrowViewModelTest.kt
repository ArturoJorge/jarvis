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

    private fun vm(repo: () -> List<CalendarEvent>) = TomorrowViewModel(
        object : CalendarRepository {
            override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime) = repo()
            override suspend fun createEvent(p: com.arturojorge.jarvis.chat.EventProposal) = error("no se usa")
        },
        store,
    ) { now }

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
}
