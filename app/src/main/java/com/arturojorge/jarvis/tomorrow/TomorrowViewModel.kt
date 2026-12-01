package com.arturojorge.jarvis.tomorrow

import com.arturojorge.jarvis.notify.todayWindow
import com.arturojorge.jarvis.week.hoursPerDay
import android.app.PendingIntent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.claude.rethrowFatal
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.settings.SettingsStore
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.Job
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface TomorrowUiState {
    data object Loading : TomorrowUiState
    /** [suggestion] solo existe en modo Mañana; [busyHours] son las horas ocupadas del día mostrado. */
    data class Ready(
        val mode: HomeMode,
        val window: DayWindow,
        val suggestion: AlarmSuggestion?,
        val events: List<CalendarEvent>,
        val busyHours: Double,
        /** Forma del día completo para la línea (también lo que ya pasó) y su descripción para TalkBack. */
        val profile: List<Float> = emptyList(),
        val lineDescription: String = "",
    ) : TomorrowUiState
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

    /** Deslizar hacia abajo: recarga sin tapar lo que se ve; la pantalla muestra el indicador mientras tanto. */
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    // Cada cambio de ajustes (prep, dayStart...) recalcula; la primera emisión hace la carga inicial.
    init {
        viewModelScope.launch { settings.settings.distinctUntilChanged().collect { refresh() } }
    }

    fun refresh() {
        job?.cancel()
        if (_state.value is TomorrowUiState.Ready) _refreshing.value = true else _state.value = TomorrowUiState.Loading
        job = viewModelScope.launch {
            try {
                _state.value = try {
                    val s = settings.settings.first()
                    val now = clock()
                    val mode = homeMode(now.toLocalTime(), s.dayStart)
                    val w = if (mode == HomeMode.TODAY) todayWindow(now, s.dayStart) else tomorrowWindow(now, s.dayStart)
                    // Google devuelve lo que toca la ventana (de dayStart a dayStart): un día completo de otra fecha no es de este día.
                    val events = calendar.listEvents(w.from, w.to).filter { !it.allDay || it.date == w.day }
                    val busy = hoursPerDay(events, w.day, now.zone).getValue(w.day)
                    val profile = dayProfile(events, w.day, now.zone)
                    val description = lineDescription(if (mode == HomeMode.TODAY) "Hoy" else "Mañana", events)
                    when (mode) {
                        HomeMode.TODAY -> TomorrowUiState.Ready(mode, w, null, remainingToday(events, now), busy, profile, description)
                        HomeMode.TOMORROW -> TomorrowUiState.Ready(
                            mode, w, suggestAlarm(events, w, Duration.ofMinutes(s.prepMinutes.toLong())), events, busy, profile, description,
                        )
                    }
                } catch (e: AuthRequiredException) {
                    TomorrowUiState.NeedsGoogle(e.consent)
                } catch (e: Throwable) {
                    e.rethrowFatal()
                    TomorrowUiState.Error("No se pudo leer el calendario. Revisa tu conexión.")
                }
            } finally {
                // Solo si sigue siendo la recarga vigente: una cancelada no apaga el indicador de la nueva.
                if (job === coroutineContext[Job]) _refreshing.value = false
            }
        }
    }
}
