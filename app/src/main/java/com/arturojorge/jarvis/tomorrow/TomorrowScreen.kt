package com.arturojorge.jarvis.tomorrow

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.Manifest
import android.os.Build
import android.content.ActivityNotFoundException
import android.widget.Toast
import java.time.format.DateTimeFormatter
import java.util.Locale

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
private val dayHeader = DateTimeFormatter.ofPattern("EEE d/M", Locale("es"))

@Composable
fun TomorrowScreen(vm: TomorrowViewModel, onOpenSettings: () -> Unit) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose {} }
    val launcher = rememberLauncherForActivityResult(StartIntentSenderForResult()) { vm.refresh() }
    val notifLauncher = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) } // no-op once granted/denied twice
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            is TomorrowUiState.Ready -> {
                Text("Mañana · ${s.window.day.format(dayHeader).replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.titleMedium)
                when (val g = s.suggestion) {
                    AlarmSuggestion.NothingEarly -> Text("Mañana no tienes nada temprano")
                    is AlarmSuggestion.Suggested -> {
                        val t = g.alarmAt.toLocalTime()
                        Text("Primer evento: ${g.first.title} (${g.first.start?.format(hhmm).orEmpty()})")
                        Button(onClick = {
                            try { context.startActivity(setAlarmIntent(t, g.first.title)) }
                            catch (_: ActivityNotFoundException) { Toast.makeText(context, "No hay una app de reloj para poner la alarma.", Toast.LENGTH_SHORT).show() }
                        }) {
                            Text("Poner alarma a las ${t.format(hhmm)}")
                        }
                    }
                }
                s.events.forEach { Text("${if (it.allDay) "Todo el día" else it.start?.format(hhmm).orEmpty()}  ${it.title}") }
            }
        }
    }
}
