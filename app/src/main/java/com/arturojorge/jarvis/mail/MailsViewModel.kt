package com.arturojorge.jarvis.mail

import android.app.PendingIntent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arturojorge.jarvis.claude.rethrowFatal
import com.arturojorge.jarvis.claude.userMessageFor
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import java.time.ZonedDateTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface MailsUiState {
    data object Loading : MailsUiState
    data object Empty : MailsUiState
    /** [unread]: ids sin leer según Gmail ahora; null si no se pudo consultar. */
    data class Ready(val daily: DailySummary, val unread: Set<String>? = null, val specialized: Boolean = true) : MailsUiState
    data class NeedsGoogle(val consent: PendingIntent?) : MailsUiState
    data class Error(val message: String) : MailsUiState
}

class MailsViewModel(
    private val fetch: suspend (since: ZonedDateTime) -> List<MailItem>,
    private val summarizer: MailSummarizer,
    private val rules: UrgencyRulesStore,
    private val store: DailySummaryStore,
    private val unreadIds: (suspend (since: ZonedDateTime) -> Set<String>)? = null,
    /** false = lista simple, ningún mail pasa por Claude ni se guarda. */
    private val useClaude: suspend () -> Boolean = { true },
    private val clock: () -> ZonedDateTime,
) : ViewModel() {
    private val _state = MutableStateFlow<MailsUiState>(MailsUiState.Loading)
    val state: StateFlow<MailsUiState> = _state

    private var job: Job? = null

    /** Al abrir la pestaña: muestra el resumen guardado si es de hoy (cada resumen se paga); si no, genera uno. */
    fun onOpen() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            if (!claudeOn()) {
                _state.value = MailsUiState.Loading
                generateSimple()
                return@launch
            }
            val saved = store.load()
            val now = clock()
            if (saved != null && saved.at.withZoneSameInstant(now.zone).toLocalDate() == now.toLocalDate()) {
                _state.value = ready(saved)
            } else {
                _state.value = MailsUiState.Loading
                generate()
            }
        }
    }

    fun refresh() {
        job?.cancel()
        _state.value = MailsUiState.Loading
        job = viewModelScope.launch { if (claudeOn()) generate() else generateSimple() }
    }

    /** Si leer el ajuste falla (DataStore/Keystore), cae a la lista simple en vez de crashear. */
    private suspend fun claudeOn() = try { useClaude() } catch (e: Throwable) { e.rethrowFatal(); false }

    private suspend fun generateSimple() {
        _state.value = try {
            val now = clock()
            simpleDaily(fetch(now.minusHours(24)), now)
                ?.let { d -> MailsUiState.Ready(d, d.mails.filter { it.unread }.map { it.id }.toSet(), specialized = false) }
                ?: MailsUiState.Empty
        } catch (e: AuthRequiredException) {
            MailsUiState.NeedsGoogle(e.consent)
        } catch (e: Throwable) {
            e.rethrowFatal()
            MailsUiState.Error(userMessageFor(e))
        }
    }

    /** Consulta qué está sin leer ahora (sin llamar a Claude); si falla, la pantalla usa lo guardado con el resumen. */
    private suspend fun ready(d: DailySummary): MailsUiState.Ready {
        val fetch = unreadIds ?: return MailsUiState.Ready(d)
        val unread = try {
            fetch(d.at.minusHours(24))
        } catch (e: Throwable) {
            e.rethrowFatal()
            null
        }
        return MailsUiState.Ready(d, unread)
    }

    private suspend fun generate() {
        _state.value = try {
            generateDailySummary(fetch, summarizer, rules.rules.first(), store, clock())
                ?.let { ready(it) } ?: MailsUiState.Empty
        } catch (e: AuthRequiredException) {
            MailsUiState.NeedsGoogle(e.consent)
        } catch (e: Throwable) {
            e.rethrowFatal()
            MailsUiState.Error(userMessageFor(e))
        }
    }
}
