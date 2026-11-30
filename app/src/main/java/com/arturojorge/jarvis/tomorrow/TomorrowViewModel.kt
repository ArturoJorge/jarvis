package com.arturojorge.jarvis.tomorrow

import android.app.PendingIntent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.settings.SettingsStore
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface TomorrowUiState {
    data object Loading : TomorrowUiState
    data class Ready(val window: DayWindow, val suggestion: AlarmSuggestion, val events: List<CalendarEvent>) : TomorrowUiState
    data class NeedsGoogle(val consent: PendingIntent?) : TomorrowUiState
    data class Error(val message: String) : TomorrowUiState
}

class TomorrowViewModel(
    private val calendar: CalendarRepository,
    private val settings: SettingsStore,
    private val clock: () -> ZonedDateTime,
) : ViewModel() {
    private val _state = MutableStateFlow<TomorrowUiState>(TomorrowUiState.Loading)
    val state: StateFlow<TomorrowUiState> = _state

    private var job: Job? = null

    // Cada cambio de ajustes (prep, dayStart...) recalcula; la primera emisión hace la carga inicial.
    init {
        viewModelScope.launch { settings.settings.distinctUntilChanged().collect { refresh() } }
    }

    fun refresh() {
        job?.cancel()
        _state.value = TomorrowUiState.Loading
        job = viewModelScope.launch {
            _state.value = try {
                val s = settings.settings.first()
                val w = tomorrowWindow(clock(), s.dayStart)
                val events = calendar.listEvents(w.from, w.to)
                TomorrowUiState.Ready(w, suggestAlarm(events, w, Duration.ofMinutes(s.prepMinutes.toLong())), events)
            } catch (e: AuthRequiredException) {
                TomorrowUiState.NeedsGoogle(e.consent)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TomorrowUiState.Error("No se pudo leer el calendario. Revisa tu conexión.")
            }
        }
    }
}
