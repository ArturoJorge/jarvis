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
    data class Ready(val daily: DailySummary) : MailsUiState
    data class NeedsGoogle(val consent: PendingIntent?) : MailsUiState
    data class Error(val message: String) : MailsUiState
}

class MailsViewModel(
    private val fetch: suspend (since: ZonedDateTime) -> List<MailItem>,
    private val summarizer: MailSummarizer,
    private val rules: UrgencyRulesStore,
    private val store: DailySummaryStore,
    private val clock: () -> ZonedDateTime,
) : ViewModel() {
    private val _state = MutableStateFlow<MailsUiState>(MailsUiState.Loading)
    val state: StateFlow<MailsUiState> = _state

    private var job: Job? = null

    /** Al abrir la pestaña: muestra el resumen guardado si es de hoy (cada resumen se paga); si no, genera uno. */
    fun onOpen() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val saved = store.load()
            val now = clock()
            if (saved != null && saved.at.withZoneSameInstant(now.zone).toLocalDate() == now.toLocalDate()) {
                _state.value = MailsUiState.Ready(saved)
            } else {
                _state.value = MailsUiState.Loading
                generate()
            }
        }
    }

    fun refresh() {
        job?.cancel()
        _state.value = MailsUiState.Loading
        job = viewModelScope.launch { generate() }
    }

    private suspend fun generate() {
        _state.value = try {
            generateDailySummary(fetch, summarizer, rules.rules.first(), store, clock())
                ?.let { MailsUiState.Ready(it) } ?: MailsUiState.Empty
        } catch (e: AuthRequiredException) {
            MailsUiState.NeedsGoogle(e.consent)
        } catch (e: Throwable) {
            e.rethrowFatal()
            MailsUiState.Error(userMessageFor(e))
        }
    }
}
