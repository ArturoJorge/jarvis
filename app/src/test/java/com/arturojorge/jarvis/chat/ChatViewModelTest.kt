package com.arturojorge.jarvis.chat

import com.arturojorge.jarvis.tasks.TasksRepository
import com.anthropic.models.messages.MessageParam
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.settings.SettingsStore
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import com.arturojorge.jarvis.settings.inMemoryDataStore
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val zone = ZoneId.of("UTC")
    private val proposal = EventProposal("Dentista", false, LocalDate.of(2026, 12, 3), LocalTime.of(17, 0), LocalTime.of(18, 0), null)
    private val gate = CompletableDeferred<Unit>()
    private var creates = 0
    private val calendar = object : CalendarRepository {
        override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime) = emptyList<com.arturojorge.jarvis.calendar.CalendarEvent>()
        override suspend fun createEvent(p: EventProposal) {
            creates++
            gate.await()
        }
    }
    private val rules = UrgencyRulesStore(inMemoryDataStore())
    private val createdTasks = mutableListOf<String>()
    private val tasks = object : TasksRepository {
        override suspend fun pending(dueBefore: LocalDate) = emptyList<com.arturojorge.jarvis.tasks.TaskItem>()
        override suspend fun create(title: String, due: LocalDate, notes: String?) { createdTasks += title }
        override suspend fun complete(id: String) = error("no se usa")
    }
    private val engine = object : ChatEngine({ null }, ChatTools(calendar, rules, zone), SettingsStore(inMemoryDataStore()), { ZonedDateTime.now(zone) }) {
        override suspend fun send(history: List<MessageParam>, userText: String, onText: (String) -> Unit) =
            ChatTurn(history, listOf(ChatItem.ProposalCard(proposal, CardStatus.PENDING)))
    }

    private fun ChatViewModel.card() = items.value.filterIsInstance<ChatItem.ProposalCard>().single()

    @Test fun double_confirm_creates_once() {
        val vm = ChatViewModel(engine, calendar, tasks, rules)
        vm.send("el jueves a las 5 dentista")
        val pending = vm.card()
        vm.confirm(pending)
        vm.confirm(pending)
        vm.confirm(vm.card())
        assertEquals(CardStatus.SAVING, vm.card().status)
        // Editar y Descartar no actúan mientras se guarda.
        vm.edit(vm.card(), proposal.copy(title = "Otro"))
        vm.discard(vm.card())
        vm.discard(pending)
        assertEquals(CardStatus.SAVING, vm.card().status)
        gate.complete(Unit)
        assertEquals(1, creates)
        assertEquals(ChatItem.ProposalCard(proposal, CardStatus.CONFIRMED), vm.card())
    }

    @Test fun confirm_task_creates_task_not_event() {
        val task = TaskProposal("TP", LocalDate.of(2026, 12, 4), null)
        val taskEngine = object : ChatEngine({ null }, ChatTools(calendar, rules, zone), SettingsStore(inMemoryDataStore()), { ZonedDateTime.now(zone) }) {
            override suspend fun send(history: List<MessageParam>, userText: String, onText: (String) -> Unit) =
                ChatTurn(history, listOf(ChatItem.ProposalCard(task, CardStatus.PENDING)))
        }
        val vm = ChatViewModel(taskEngine, calendar, tasks, rules)
        vm.send("entrega del TP el jueves")
        vm.confirm(vm.card())
        assertEquals(listOf("TP"), createdTasks)
        assertEquals(0, creates)
        assertEquals(CardStatus.CONFIRMED, vm.card().status)
    }
}
