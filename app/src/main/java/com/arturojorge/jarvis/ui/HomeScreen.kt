package com.arturojorge.jarvis.ui

import androidx.compose.foundation.layout.height
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.arturojorge.jarvis.voice.rememberVoiceInput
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
fun HomeScreen(day: TomorrowViewModel, chat: ChatViewModel, onOpenSettings: () -> Unit, talkRequests: Int = 0) {
    var expandedPref by rememberSaveable { mutableStateOf(false) }
    val items by chat.items.collectAsState()
    // La conversación vive en memoria: si Android cerró el proceso, no se abre un chat vacío.
    val busy by chat.busy.collectAsState()
    val context = LocalContext.current
    val busyMsg = "Jarvis está respondiendo. Intenta en un momento."
    val voice = rememberVoiceInput { text ->
        if (busy) Toast.makeText(context, busyMsg, Toast.LENGTH_SHORT).show()
        else { chat.send(text); expandedPref = true }
    }
    LifecycleResumeEffect(voice) { onPauseOrDispose { if (voice.listening) voice.stop() } }
    // Con el micrófono abierto se ve el círculo aunque todavía no haya conversación.
    val expanded = expandedPref && (items.isNotEmpty() || voice.listening)
    val micLauncher = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (granted) { voice.start(); expandedPref = true }
        else Toast.makeText(context, "Jarvis necesita el micrófono para escucharte.", Toast.LENGTH_SHORT).show()
    }
    // Rutina compartida del micrófono (el atajo de la app la reutiliza).
    fun onMic() {
        when {
            voice.listening -> voice.stop()
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> {
                voice.start(); expandedPref = true
            }
            else -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    // Atajo "Hablar": solo empieza a escuchar, nunca corta; un pedido ya atendido no se repite.
    var handledTalk by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(talkRequests) {
        if (talkRequests > handledTalk) {
            handledTalk = talkRequests
            when {
                !voice.available -> Toast.makeText(context, "Este teléfono no tiene reconocimiento de voz.", Toast.LENGTH_SHORT).show()
                busy -> Toast.makeText(context, busyMsg, Toast.LENGTH_SHORT).show()
                !voice.listening -> onMic()
            }
        }
    }
    voice.error?.let { msg ->
        LaunchedEffect(msg) { Toast.makeText(context, msg, Toast.LENGTH_SHORT).show(); voice.clearError() }
    }
    val dayState by day.state.collectAsState()
    val live by chat.live.collectAsState()
    val pulses by chat.pulses.collectAsState()
    BackHandler(enabled = expanded) { expandedPref = false }
    // Acá y no en TomorrowScreen: esa vista sale de la composición al expandir el chat, y cada "Cerrar"
    // volvería a cargar el calendario y a pedir el permiso de notificaciones.
    LifecycleResumeEffect(Unit) { day.refresh(); onPauseOrDispose {} }
    val notifLauncher = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    Column(Modifier.fillMaxSize()) {
        if (expanded) {
            JarvisOrb(orbState(busy, live, voice.listening), if (voice.listening) voice.partials.toLong() else pulses, Modifier.fillMaxWidth().height(96.dp).padding(vertical = 8.dp), level = voice.level)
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
        ChatInput(chat, voice, onMic = ::onMic) { expandedPref = true }
    }
}
