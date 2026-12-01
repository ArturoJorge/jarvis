package com.arturojorge.jarvis.chat

import com.arturojorge.jarvis.tasks.TasksRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anthropic.models.messages.MessageParam
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.claude.rethrowFatal
import com.arturojorge.jarvis.claude.userMessageFor
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.google.GoogleHttpException
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ChatViewModel(
    private val engine: ChatEngine,
    private val calendar: CalendarRepository,
    private val tasks: TasksRepository,
    private val rules: UrgencyRulesStore,
) : ViewModel() {
    private val _items = MutableStateFlow<List<ChatItem>>(emptyList())
    val items: StateFlow<List<ChatItem>> = _items
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    private val _live = MutableStateFlow<String?>(null)
    /** Texto recibido en el turno en curso (todas las vueltas); null si no hay turno o aún no llegó texto. */
    val live: StateFlow<String?> = _live
    private val _pulses = MutableStateFlow(0L)
    /** Un incremento por cada delta de texto; nunca se reinicia. */
    val pulses: StateFlow<Long> = _pulses

    // Solo en memoria: la conversación dura lo que dura la pantalla.
    private var history = emptyList<MessageParam>()

    fun send(text: String) {
        val t = text.trim()
        if (t.isEmpty() || _busy.value) return
        _items.update { it + ChatItem.User(t) }
        _busy.value = true
        viewModelScope.launch {
            try {
                // onText corre en Dispatchers.IO: solo StateFlow, que es thread-safe.
                val turn = engine.send(history, t) { delta ->
                    _live.update { (it ?: "") + delta }
                    _pulses.update { it + 1 }
                }
                history = turn.history
                _live.value = null // antes de agregar los ítems finales: la respuesta no se ve dos veces
                _items.update { it + turn.items }
            } catch (e: Throwable) {
                e.rethrowFatal()
                _items.update { it + ChatItem.ErrorNote(userMessageFor(e)) }
            } finally {
                _live.value = null
                _busy.value = false
            }
        }
    }

    /** Único camino que crea un evento o una tarea: el usuario tocó Confirmar. */
    fun confirm(card: ChatItem.ProposalCard) {
        val saving = card.copy(status = CardStatus.SAVING)
        if (!replaceIfPending(card, saving)) return
        viewModelScope.launch {
            val note = try {
                when (val p = card.proposal) {
                    is EventProposal -> calendar.createEvent(p)
                    is TaskProposal -> tasks.create(p.title, p.due, p.notes)
                    is EventChangeProposal -> calendar.changeEvent(p)
                    is EventDeleteProposal -> calendar.deleteEvent(p)
                }
                replace(saving, saving.copy(status = CardStatus.CONFIRMED))
                return@launch
            } catch (e: AuthRequiredException) {
                "Reconecta Google en Ajustes."
            } catch (e: Throwable) {
                e.rethrowFatal()
                val gone = e is GoogleHttpException && (e.code == 404 || e.code == 410)
                when {
                    gone && (card.proposal is EventChangeProposal || card.proposal is EventDeleteProposal) -> "Ese evento ya no existe."
                    card.proposal is TaskProposal -> "No se pudo crear la tarea. Revisa tu conexión."
                    card.proposal is EventChangeProposal -> "No se pudo cambiar el evento. Revisa tu conexión."
                    card.proposal is EventDeleteProposal -> "No se pudo borrar el evento. Revisa tu conexión."
                    else -> "No se pudo crear el evento. Revisa tu conexión."
                }
            }
            _items.update { l -> l.map { if (it === saving) card else it } + ChatItem.ErrorNote(note) }
        }
    }

    fun discard(card: ChatItem.ProposalCard) {
        replaceIfPending(card, card.copy(status = CardStatus.DISCARDED))
    }

    fun edit(card: ChatItem.ProposalCard, proposal: Proposal) {
        replaceIfPending(card, card.copy(proposal = proposal))
    }

    fun undoRule(item: ChatItem.RuleSaved) {
        viewModelScope.launch { rules.remove(item.rule) }
        _items.update { l -> l.filterNot { it === item } }
    }

    // Por identidad: dos tarjetas iguales en el chat siguen siendo tarjetas distintas.
    private fun replace(old: ChatItem, new: ChatItem) = _items.update { l -> l.map { if (it === old) new else it } }

    /** Solo actúa si [card] sigue en la lista actual y está PENDING (evita actuar sobre una copia vieja). */
    private fun replaceIfPending(card: ChatItem.ProposalCard, new: ChatItem): Boolean {
        val current = _items.value
        if (current.none { it === card } || card.status != CardStatus.PENDING) return false
        _items.value = current.map { if (it === card) new else it }
        return true
    }
}
