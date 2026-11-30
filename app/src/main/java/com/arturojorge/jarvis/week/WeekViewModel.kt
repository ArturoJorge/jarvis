package com.arturojorge.jarvis.week

import android.app.PendingIntent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.claude.rethrowFatal
import com.arturojorge.jarvis.claude.userMessageFor
import com.arturojorge.jarvis.google.AuthRequiredException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface WeekUiState {
    data object Loading : WeekUiState
    data class Ready(val hours: Map<LocalDate, Double>, val total: Double, val eventsByDay: Map<LocalDate, List<CalendarEvent>>) : WeekUiState
    data class NeedsGoogle(val consent: PendingIntent?) : WeekUiState
    data class Error(val message: String) : WeekUiState
}

class WeekViewModel(
    private val calendar: CalendarRepository,
    private val clock: () -> ZonedDateTime,
) : ViewModel() {
    private val _state = MutableStateFlow<WeekUiState>(WeekUiState.Loading)
    val state: StateFlow<WeekUiState> = _state

    private val _selectedDay = MutableStateFlow(clock().toLocalDate()) // hoy siempre cae en la semana actual
    val selectedDay: StateFlow<LocalDate> = _selectedDay

    fun select(day: LocalDate) { _selectedDay.value = day }

    private var job: Job? = null

    init { refresh() }

    private companion object { const val GENERIC = "Algo salió mal. Intenta de nuevo." }

    fun refresh() {
        job?.cancel()
        _state.value = WeekUiState.Loading
        job = viewModelScope.launch {
            _state.value = try {
                val now = clock()
                val start = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val from = start.atStartOfDay(now.zone)
                val events = calendar.listEvents(from, from.plusDays(7))
                val hours = hoursPerDay(events, start, now.zone)
                if (_selectedDay.value !in start..start.plusDays(6)) _selectedDay.value = now.toLocalDate()
                WeekUiState.Ready(hours, hours.values.sum(), eventsPerDay(events, start, now.zone))
            } catch (e: AuthRequiredException) {
                WeekUiState.NeedsGoogle(e.consent)
            } catch (e: Throwable) {
                e.rethrowFatal()
                WeekUiState.Error(userMessageFor(e, GENERIC))
            }
        }
    }
}
