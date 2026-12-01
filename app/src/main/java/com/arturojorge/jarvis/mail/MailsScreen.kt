package com.arturojorge.jarvis.mail

import java.time.ZonedDateTime
import com.arturojorge.jarvis.notify.senderName
import androidx.compose.ui.Alignment
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun MailsScreen(vm: MailsViewModel, onOpenSettings: () -> Unit) {
    val state by vm.state.collectAsState()
    LifecycleResumeEffect(Unit) { vm.onOpen(); onPauseOrDispose {} }
    val launcher = rememberLauncherForActivityResult(StartIntentSenderForResult()) { vm.refresh() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (val s = state) {
            MailsUiState.Loading -> Text("Cargando…")
            MailsUiState.Empty -> {
                Text("No hay mails nuevos en las últimas 24 h")
                Button(onClick = vm::refresh) { Text("Actualizar") }
            }
            is MailsUiState.Error -> {
                Text(s.message)
                Button(onClick = vm::refresh) { Text("Reintentar") }
            }
            is MailsUiState.NeedsGoogle -> {
                if (s.consent != null) {
                    Text("Conecta tu cuenta de Google para ver tus mails.")
                    Button(onClick = { launcher.launch(IntentSenderRequest.Builder(s.consent.intentSender).build()) }) {
                        Text("Conectar Google")
                    }
                } else {
                    Text("Conecta tu cuenta de Google desde Ajustes para ver tus mails.")
                    Button(onClick = onOpenSettings) { Text("Ir a Ajustes") }
                }
            }
            is MailsUiState.Ready -> ReadyContent(s, vm::refresh)
        }
    }
}

private const val READ_SHOWN = 5

@Composable
private fun ReadyContent(s: MailsUiState.Ready, onRefresh: () -> Unit) {
    val now = ZonedDateTime.now()
    val sections = mailSections(s.daily, s.unread)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            (if (s.specialized) "Resumen" else "Mails") + " de las ${s.daily.at.withZoneSameInstant(now.zone).format(DateTimeFormatter.ofPattern("HH:mm"))}",
            Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
        )
        TextButton(onClick = onRefresh) { Text("Actualizar") }
    }
    val unreadCount = sections.urgentUnread.size + sections.otherUnread.size
    Text("Sin leer · $unreadCount", style = MaterialTheme.typography.titleMedium)
    if (unreadCount == 0) Text("No tienes mails sin leer", color = MaterialTheme.colorScheme.onSurfaceVariant)
    sections.urgentUnread.forEach { UrgentCard(it, now) }
    sections.otherUnread.forEach { MailRow(it, now) }

    if (s.specialized) {
        Text("Resumen general", style = MaterialTheme.typography.titleMedium)
        Text(s.daily.summary.resumenGeneral)
    }

    if (sections.read.isNotEmpty()) {
        Text("Leídos · ${sections.read.size}", style = MaterialTheme.typography.titleMedium)
        var all by remember { mutableStateOf(false) }
        (if (all) sections.read else sections.read.take(READ_SHOWN)).forEach { MailRow(it, now) }
        val hidden = sections.read.size - READ_SHOWN
        if (!all && hidden > 0) TextButton(onClick = { all = true }) { Text("Ver $hidden más") }
    }
}

private fun openInGmail(context: Context, mail: SavedMail) {
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.google.com/mail/u/0/#inbox/${mail.threadId}"))) }
    catch (_: ActivityNotFoundException) { Toast.makeText(context, "No hay una app para abrir el mail.", Toast.LENGTH_SHORT).show() }
}

private fun header(e: MailEntry, now: ZonedDateTime) =
    senderName(e.mail.from) + (e.date?.let { " · ${mailTime(it, now)}" } ?: "")

/** Urgente sin leer: tarjeta con una franja de alerta a la izquierda (la alerta marca, no tiñe el fondo). */
@Composable
private fun UrgentCard(e: MailEntry, now: ZonedDateTime) {
    val context = LocalContext.current
    val alert = MaterialTheme.colorScheme.error
    Card(Modifier.fillMaxWidth().clickable { openInGmail(context, e.mail) }) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(alert))
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(header(e, now), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(subjectOrPlaceholder(e.mail.subject), style = MaterialTheme.typography.titleSmall)
                e.verdict?.resumen?.takeIf { it.isNotBlank() }?.let { Text(it) }
                e.verdict?.motivo?.takeIf { it.isNotBlank() }?.let { Text("Es urgente: $it", color = alert) }
            }
        }
    }
}

/** Fila simple; un urgente ya leído conserva una marca de alerta. */
@Composable
private fun MailRow(e: MailEntry, now: ZonedDateTime) {
    val context = LocalContext.current
    val urgent = e.verdict?.urgente == true
    Column(Modifier.fillMaxWidth().clickable { openInGmail(context, e.mail) }.padding(vertical = 6.dp)) {
        Text(
            (if (urgent) "● " else "") + header(e, now),
            style = MaterialTheme.typography.labelLarge,
            color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(subjectOrPlaceholder(e.mail.subject))
        e.verdict?.resumen?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
