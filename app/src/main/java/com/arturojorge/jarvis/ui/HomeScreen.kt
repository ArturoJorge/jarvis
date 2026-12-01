package com.arturojorge.jarvis.ui

import java.time.ZonedDateTime
import com.arturojorge.jarvis.tomorrow.nowFraction
import com.arturojorge.jarvis.tomorrow.TomorrowUiState
import com.arturojorge.jarvis.tomorrow.HomeMode
import com.arturojorge.jarvis.tomorrow.DayLine
import androidx.compose.foundation.layout.height
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arturojorge.jarvis.chat.ChatConversation
import com.arturojorge.jarvis.chat.ChatInput
import com.arturojorge.jarvis.chat.ChatViewModel
import com.arturojorge.jarvis.tomorrow.TomorrowScreen
import com.arturojorge.jarvis.tomorrow.TomorrowViewModel
import com.arturojorge.jarvis.tomorrow.summaryLine

/** Inicio: el día (Hoy o Mañana) y la caja para hablar con Jarvis; al enviar, la conversación se expande en la misma pantalla. */
@Composable
fun HomeScreen(day: TomorrowViewModel, chat: ChatViewModel, onOpenSettings: () -> Unit) {
    var expandedPref by rememberSaveable { mutableStateOf(false) }
    val items by chat.items.collectAsState()
    // La conversación vive en memoria: si Android cerró el proceso, no se abre un chat vacío.
    val expanded = expandedPref && items.isNotEmpty()
    val dayState by day.state.collectAsState()
    val busy by chat.busy.collectAsState()
    BackHandler(enabled = expanded) { expandedPref = false }
    // Acá y no en TomorrowScreen: esa vista sale de la composición al expandir el chat, y cada "Cerrar"
    // volvería a cargar el calendario y a pedir el permiso de notificaciones.
    LifecycleResumeEffect(Unit) { day.refresh(); onPauseOrDispose {} }
    val notifLauncher = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    Column(Modifier.fillMaxSize()) {
        if (expanded) {
            // En el chat la línea queda chica arriba y hace de visualizador mientras Claude responde.
            (dayState as? TomorrowUiState.Ready)?.let { r ->
                DayLine(
                    r.profile, if (r.mode == HomeMode.TODAY) nowFraction(ZonedDateTime.now()) else null, busy, r.lineDescription,
                    Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 16.dp), labels = false,
                )
            }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(dayState.summaryLine().orEmpty(), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { expandedPref = false }) { Text("Cerrar") }
            }
            ChatConversation(chat, Modifier.weight(1f).fillMaxWidth())
        } else {
            TomorrowScreen(day, onOpenSettings, Modifier.weight(1f).fillMaxWidth(), chatBusy = busy)
            if (items.isNotEmpty()) {
                TextButton(onClick = { expandedPref = true }, Modifier.padding(horizontal = 8.dp)) { Text("Seguir la conversación") }
            }
        }
        ChatInput(chat) { expandedPref = true }
    }
}
