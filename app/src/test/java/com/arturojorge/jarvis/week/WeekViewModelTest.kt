package com.arturojorge.jarvis.week

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.google.GoogleHttpException
import com.arturojorge.jarvis.tasks.TaskItem
import com.arturojorge.jarvis.tasks.TasksRepository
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

    /** Fake de Tasks: [items] mutables; [failComplete] hace fallar complete(). */
    private class FakeTasks(
        var items: List<TaskItem> = emptyList(),
        val failList: Boolean = false,
        val failComplete: Boolean = false,
        val gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null,
    ) : TasksRepository {
        override suspend fun pending(dueBefore: LocalDate): List<TaskItem> {
            if (failList) throw GoogleHttpException(403)
            return items.filter { it.due < dueBefore }
        }
        override suspend fun create(title: String, due: LocalDate, notes: String?) = error("no se usa")
        override suspend fun complete(id: String) {
            gate?.await()
            if (failComplete) throw GoogleHttpException(500)
            items = items.filterNot { it.id == id }
        }
    }

        private fun vm(tasks: TasksRepository = FakeTasks(), repo: () -> List<CalendarEvent>) = WeekViewModel(
        object : CalendarRepository {
            override suspend fun getEvent(id: String): com.arturojorge.jarvis.calendar.CalendarEvent? = null
            override suspend fun getSeries(id: String): com.arturojorge.jarvis.calendar.SeriesInfo? = null
            override suspend fun changeEvent(p: com.arturojorge.jarvis.chat.EventChangeProposal) = error("no se usa")
            override suspend fun deleteEvent(p: com.arturojorge.jarvis.chat.EventDeleteProposal) = error("no se usa")
            override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime) = repo()
            override suspend fun createEvent(p: com.arturojorge.jarvis.chat.EventProposal) = error("no se usa")
        },
        tasks,
    ) { thursday }

    private val tp = TaskItem("tp", "TP", LocalDate.of(2026, 12, 4))
    private val late = TaskItem("late", "Informe", LocalDate.of(2026, 11, 28))
    private val nextWeek = TaskItem("next", "Otro", LocalDate.of(2026, 12, 9))

    @Test fun tasks_loaded_for_week() {
        val s = vm(FakeTasks(listOf(tp, nextWeek, late))) { emptyList() }.state.value as WeekUiState.Ready
        assertEquals(TasksSection.Loaded(listOf(late, tp)), s.tasks)
    }

    @Test fun tasks_failure_keeps_week() {
        val s = vm(FakeTasks(failList = true)) { emptyList() }.state.value as WeekUiState.Ready
        assertEquals(TasksSection.Failed, s.tasks)
        assertEquals(7, s.hours.size)
    }

    @Test fun complete_removes_task() {
        val v = vm(FakeTasks(listOf(tp, late))) { emptyList() }
        v.complete(tp)
        assertEquals(TasksSection.Loaded(listOf(late)), (v.state.value as WeekUiState.Ready).tasks)
        assertEquals(null, v.taskError.value)
    }

    @Test fun complete_failure_restores_and_reports() {
        val v = vm(FakeTasks(listOf(tp, late), failComplete = true)) { emptyList() }
        v.complete(tp)
        assertEquals(TasksSection.Loaded(listOf(late, tp)), (v.state.value as WeekUiState.Ready).tasks)
        assertEquals("No se pudo completar la tarea", v.taskError.value)
    }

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
                override suspend fun getEvent(id: String): com.arturojorge.jarvis.calendar.CalendarEvent? = null
                override suspend fun getSeries(id: String): com.arturojorge.jarvis.calendar.SeriesInfo? = null
                override suspend fun changeEvent(p: com.arturojorge.jarvis.chat.EventChangeProposal) = error("no se usa")
                override suspend fun deleteEvent(p: com.arturojorge.jarvis.chat.EventDeleteProposal) = error("no se usa")
                override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime): List<CalendarEvent> {
                    range = from to to
                    return emptyList()
                }
                override suspend fun createEvent(p: com.arturojorge.jarvis.chat.EventProposal) = error("no se usa")
            },
            FakeTasks(),
        ) { ZonedDateTime.of(2026, 12, 6, 23, 0, 0, 0, zone) }
        val monday = ZonedDateTime.of(2026, 11, 30, 0, 0, 0, 0, zone)
        assertEquals(monday, range!!.first)
        assertEquals(monday.plusDays(7), range!!.second)
    }

    @Test fun failed_complete_after_refresh_does_not_duplicate() {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val v = vm(FakeTasks(listOf(tp), failComplete = true, gate = gate)) { emptyList() }
        v.complete(tp)
        v.refresh() // el servidor todavía la tiene: vuelve a la lista
        gate.complete(Unit)
        assertEquals(TasksSection.Loaded(listOf(tp)), (v.state.value as WeekUiState.Ready).tasks)
    }

    @Test fun ready_carries_daily_limit() {
        val v = WeekViewModel(
            object : CalendarRepository {
                override suspend fun getEvent(id: String): com.arturojorge.jarvis.calendar.CalendarEvent? = null
                override suspend fun getSeries(id: String): com.arturojorge.jarvis.calendar.SeriesInfo? = null
                override suspend fun changeEvent(p: com.arturojorge.jarvis.chat.EventChangeProposal) = error("no se usa")
                override suspend fun deleteEvent(p: com.arturojorge.jarvis.chat.EventDeleteProposal) = error("no se usa")
                override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime) = emptyList<CalendarEvent>()
                override suspend fun createEvent(p: com.arturojorge.jarvis.chat.EventProposal) = error("no se usa")
            },
            FakeTasks(),
            limit = { 8 },
        ) { thursday }
        assertEquals(8, (v.state.value as WeekUiState.Ready).limit)
    }

    // Deslizar hacia abajo: mientras recarga se sigue viendo la semana (con el indicador), no "Cargando…".
    @Test fun refresh_keeps_content_while_loading() {
        var gate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        val v = WeekViewModel(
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
            FakeTasks(),
        ) { thursday }
        gate = kotlinx.coroutines.CompletableDeferred()
        v.refresh()
        assertTrue(v.state.value is WeekUiState.Ready)
        assertEquals(true, v.refreshing.value)
        gate!!.complete(Unit)
        assertEquals(false, v.refreshing.value)
    }
}
