package com.arturojorge.jarvis.tomorrow

import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Card
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import java.time.ZonedDateTime
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.content.ActivityNotFoundException
import android.widget.Toast
import java.time.format.DateTimeFormatter
import java.util.Locale

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
private val dayHeader = DateTimeFormatter.ofPattern("EEEE d", Locale("es"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TomorrowScreen(vm: TomorrowViewModel, onOpenSettings: () -> Unit, modifier: Modifier = Modifier, chatBusy: Boolean = false) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(StartIntentSenderForResult()) { vm.refresh() }
    val refreshing by vm.refreshing.collectAsState()
    PullToRefreshBox(refreshing, onRefresh = vm::refresh, modifier = modifier) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (val s = state) {
            TomorrowUiState.Loading -> Text("Cargando…")
            is TomorrowUiState.Error -> {
                Text(s.message)
                Button(onClick = vm::refresh) { Text("Reintentar") }
            }
            is TomorrowUiState.NeedsGoogle -> {
                if (s.consent != null) {
                    Text("Conecta tu cuenta de Google para ver tu calendario.")
                    Button(onClick = { launcher.launch(IntentSenderRequest.Builder(s.consent.intentSender).build()) }) {
                        Text("Conectar Google")
                    }
                } else {
                    Text("Conecta tu cuenta de Google desde Ajustes para ver tu calendario.")
                    Button(onClick = onOpenSettings) { Text("Ir a Ajustes") }
                }
            }
            is TomorrowUiState.Ready -> DayContent(s, context, chatBusy)
        }
    }
    }
}

/** Una línea para el encabezado del chat expandido: "Hoy · 2 eventos". */
fun TomorrowUiState.summaryLine(): String? = (this as? TomorrowUiState.Ready)?.let {
    val n = it.events.size
    "${if (it.mode == HomeMode.TODAY) "Hoy" else "Mañana"} · $n ${if (n == 1) "evento" else "eventos"}"
}

private fun hours(h: Double) = if (h % 1.0 == 0.0) "${h.toInt()} h" else String.format(Locale("es"), "%.1f h", h)

@Composable
private fun DayContent(s: TomorrowUiState.Ready, context: android.content.Context, chatBusy: Boolean) {
    val today = s.mode == HomeMode.TODAY
    Text(
        "${if (today) "Hoy" else "Mañana"} · ${s.window.day.format(dayHeader)}",
        style = MaterialTheme.typography.headlineSmall,
    )
    val n = s.events.size
    Text(
        when {
            today && n == 0 -> "No te queda nada por hoy"
            today -> "Te ${if (n == 1) "queda 1 evento" else "quedan $n eventos"}"
            n == 0 -> "Mañana no tienes nada en el calendario"
            s.busyHours > 0 -> "Mañana tienes ${hours(s.busyHours)} ocupadas"
            else -> "Mañana solo tienes eventos de todo el día"
        },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    when (val g = s.suggestion) {
        null -> {}
        AlarmSuggestion.NothingEarly -> if (n > 0) Text("Mañana no tienes nada temprano")
        is AlarmSuggestion.Suggested -> {
            val t = g.alarmAt.toLocalTime()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Alarma sugerida", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(t.format(hhmm), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                }
                Button(onClick = {
                    try { context.startActivity(setAlarmIntent(t, g.first.title)) }
                    catch (_: ActivityNotFoundException) { Toast.makeText(context, "No hay una app de reloj para poner la alarma.", Toast.LENGTH_SHORT).show() }
                }) { Text("Poner alarma") }
            }
        }
    }
    val now = ZonedDateTime.now()
    s.events.forEach { e ->
        val current = today && isHappeningNow(e, now)
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(
                if (current) "ahora" else if (e.allDay) "Todo el día" else e.start?.format(hhmm).orEmpty(),
                Modifier.width(96.dp),
                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (current) FontWeight.SemiBold else null,
            )
            Text(e.title, Modifier.weight(1f), fontWeight = if (current) FontWeight.SemiBold else null)
        }
    }
    // La línea va en su propia tarjeta, debajo de la agenda.
    Card(Modifier.fillMaxWidth()) {
        DayLine(
            s.profile, if (today) nowFraction(ZonedDateTime.now()) else null, chatBusy, s.lineDescription,
            Modifier.fillMaxWidth().height(112.dp).padding(16.dp),
        )
    }
}
