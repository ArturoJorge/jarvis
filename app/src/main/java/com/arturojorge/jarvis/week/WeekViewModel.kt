package com.arturojorge.jarvis.week

import android.app.PendingIntent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.claude.rethrowFatal
import com.arturojorge.jarvis.claude.userMessageFor
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.tasks.TaskItem
import com.arturojorge.jarvis.tasks.TasksRepository
import com.arturojorge.jarvis.tasks.weekTasks
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Job
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface WeekUiState {
    data object Loading : WeekUiState
    data class Ready(
        val hours: Map<LocalDate, Double>,
        val total: Double,
        val eventsByDay: Map<LocalDate, List<CalendarEvent>>,
        val tasks: TasksSection,
        val limit: Int = 6,
    ) : WeekUiState
    data class NeedsGoogle(val consent: PendingIntent?) : WeekUiState
    data class Error(val message: String) : WeekUiState
}

sealed interface TasksSection {
    data class Loaded(val items: List<TaskItem>) : TasksSection
    data object Failed : TasksSection
}

class WeekViewModel(
    private val calendar: CalendarRepository,
    private val tasks: TasksRepository,
    /** Límite de horas por día de Ajustes; se relee en cada refresh. */
    private val limit: suspend () -> Int = { 6 },
    private val clock: () -> ZonedDateTime,
) : ViewModel() {
    private val _state = MutableStateFlow<WeekUiState>(WeekUiState.Loading)
    val state: StateFlow<WeekUiState> = _state

    private val _selectedDay = MutableStateFlow(clock().toLocalDate()) // hoy siempre cae en la semana actual
    val selectedDay: StateFlow<LocalDate> = _selectedDay

    fun select(day: LocalDate) { _selectedDay.value = day }

    private val _taskError = MutableStateFlow<String?>(null)
    val taskError: StateFlow<String?> = _taskError

    private var job: Job? = null

    /** Deslizar hacia abajo: recarga sin tapar lo que se ve; la pantalla muestra el indicador mientras tanto. */
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    init { refresh() }

    private companion object { const val GENERIC = "Algo salió mal. Intenta de nuevo." }

    /** Un error de Tasks no tapa la semana: el calendario ya pide reconectar si hace falta. */
    private suspend fun loadTasks(today: LocalDate, monday: LocalDate): TasksSection = try {
        TasksSection.Loaded(weekTasks(tasks.pending(monday.plusDays(7)), today))
    } catch (e: Throwable) {
        e.rethrowFatal()
        TasksSection.Failed
    }

    /** Saca la tarea al instante; si Tasks falla, vuelve a la lista con un aviso. */
    fun complete(task: TaskItem) {
        _taskError.value = null
        updateTasks { it - task }
        viewModelScope.launch {
            try {
                tasks.complete(task.id)
            } catch (e: Throwable) {
                e.rethrowFatal()
                // Un refresh en el medio pudo traerla de vuelta desde el servidor: no duplicar.
                updateTasks { l -> if (l.any { it.id == task.id }) l else (l + task).sortedBy { it.due } }
                _taskError.value = "No se pudo completar la tarea"
            }
        }
    }

    private fun updateTasks(f: (List<TaskItem>) -> List<TaskItem>) {
        val s = _state.value as? WeekUiState.Ready ?: return
        val t = s.tasks as? TasksSection.Loaded ?: return
        _state.value = s.copy(tasks = TasksSection.Loaded(f(t.items)))
    }

    fun refresh() {
        job?.cancel()
        _taskError.value = null
        if (_state.value is WeekUiState.Ready) _refreshing.value = true else _state.value = WeekUiState.Loading
        job = viewModelScope.launch {
            try {
                _state.value = try {
                    val now = clock()
                    val start = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    val from = start.atStartOfDay(now.zone)
                    val events = calendar.listEvents(from, from.plusDays(7))
                    val hours = hoursPerDay(events, start, now.zone)
                    if (_selectedDay.value !in start..start.plusDays(6)) _selectedDay.value = now.toLocalDate()
                    WeekUiState.Ready(hours, hours.values.sum(), eventsPerDay(events, start, now.zone), loadTasks(now.toLocalDate(), start), limit())
                } catch (e: AuthRequiredException) {
                    WeekUiState.NeedsGoogle(e.consent)
                } catch (e: Throwable) {
                    e.rethrowFatal()
                    WeekUiState.Error(userMessageFor(e, GENERIC))
                }
            } finally {
                // Solo si sigue siendo la recarga vigente: una cancelada no apaga el indicador de la nueva.
                if (job === coroutineContext[Job]) _refreshing.value = false
            }
        }
    }
}
