package com.arturojorge.jarvis.mail

import android.app.PendingIntent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arturojorge.jarvis.claude.userMessageFor
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface MailsUiState {
    data object Loading : MailsUiState
    data object Empty : MailsUiState
    data class Ready(val summary: MailSummary, val items: Map<String, MailItem>, val generatedAt: ZonedDateTime) : MailsUiState
    data class NeedsGoogle(val consent: PendingIntent?) : MailsUiState
    data class Error(val message: String) : MailsUiState
}

class MailsViewModel(
    private val fetch: suspend (since: ZonedDateTime) -> List<MailItem>,
    private val summarizer: MailSummarizer,
    private val rules: UrgencyRulesStore,
    private val clock: () -> ZonedDateTime,
) : ViewModel() {
    private val _state = MutableStateFlow<MailsUiState>(MailsUiState.Loading)
    val state: StateFlow<MailsUiState> = _state

    private var job: Job? = null
    private var last: MailsUiState.Ready? = null

    /** Al abrir la pestaña: reusa el último resumen si tiene menos de 30 min (cada resumen se paga). */
    fun onOpen() {
        if (job?.isActive == true) return
        val l = last
        if (l != null && Duration.between(l.generatedAt, clock()) < Duration.ofMinutes(30)) _state.value = l else refresh()
    }

    fun refresh() {
        job?.cancel()
        _state.value = MailsUiState.Loading
        job = viewModelScope.launch {
            _state.value = try {
                val now = clock()
                val mails = prepareBatch(fetch(now.minusHours(24)))
                if (mails.isEmpty()) {
                    MailsUiState.Empty
                } else {
                    val summary = summarizer.summarize(mails, rules.rules.first())
                    MailsUiState.Ready(summary, mails.associateBy { it.id }, now).also { last = it }
                }
            } catch (e: AuthRequiredException) {
                MailsUiState.NeedsGoogle(e.consent)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                MailsUiState.Error(userMessageFor(e))
            }
        }
    }
}
