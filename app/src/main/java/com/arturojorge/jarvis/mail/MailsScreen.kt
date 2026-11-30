package com.arturojorge.jarvis.mail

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
            is MailsUiState.Ready -> {
                Button(onClick = vm::refresh) { Text("Actualizar") }
                Text("Resumen de las ${s.daily.at.withZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))}", style = MaterialTheme.typography.titleSmall)
                Text(s.daily.summary.resumenGeneral)
                val items = s.daily.mails.associateBy { it.id }
                // Solo veredictos con un id que mandamos; urgentes primero (sortedBy es estable).
                val verdicts = s.daily.summary.mails.filter { it.id in items }.sortedBy { !it.urgente }
                verdicts.forEach { MailRow(items.getValue(it.id), it) }
                val rest = items.values.filter { m -> verdicts.none { it.id == m.id } }
                if (rest.isNotEmpty()) {
                    Text("Sin clasificar", style = MaterialTheme.typography.titleSmall)
                    rest.forEach { MailRow(it, null) }
                }
            }
        }
    }
}

@Composable
private fun MailRow(mail: SavedMail, v: MailVerdict?) {
    val context = LocalContext.current
    val urgent = v?.urgente == true
    Column(
        Modifier.fillMaxWidth().clickable {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.google.com/mail/u/0/#inbox/${mail.threadId}"))) }
            catch (_: ActivityNotFoundException) { Toast.makeText(context, "No hay una app para abrir el mail.", Toast.LENGTH_SHORT).show() }
        },
    ) {
        Text(
            (if (urgent) "URGENTE · " else "") + mail.from,
            fontWeight = FontWeight.Bold,
            color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        Text(mail.subject)
        v?.let { Text(it.resumen) }
        if (urgent && v.motivo.isNotBlank()) Text(v.motivo, color = MaterialTheme.colorScheme.error)
    }
}
