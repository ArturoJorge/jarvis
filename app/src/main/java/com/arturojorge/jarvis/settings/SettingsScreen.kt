package com.arturojorge.jarvis.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectable
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.arturojorge.jarvis.JarvisApp
import com.arturojorge.jarvis.claude.usageLines
import com.arturojorge.jarvis.google.AuthResult
import com.arturojorge.jarvis.notify.scheduleEvening
import com.arturojorge.jarvis.notify.scheduleMorning
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private fun googleStatusOf(r: AuthResult) = when (r) {
    is AuthResult.Token -> "Google conectado"
    is AuthResult.NeedsConsent -> "Esperando autorización…"
    is AuthResult.Failed -> "No se pudo conectar: ${r.cause.message ?: "error desconocido"}"
}

@Composable
fun SettingsScreen(vm: SettingsViewModel) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val app = (context.applicationContext as JarvisApp).container
    val s by vm.settings.settings.collectAsState(Settings())
    val rules by vm.rules.rules.collectAsState(emptyList())
    val usage by vm.usage.usage.collectAsState(null)
    var key by remember { mutableStateOf("") }
    var keyStatus by remember { mutableStateOf("") }
    var googleStatus by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
        scope.launch { googleStatus = googleStatusOf(vm.google.token()) }
    }
    LaunchedEffect(Unit) { keyStatus = if (vm.apiKey.load() != null) "Clave guardada" else "Sin clave" }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            key, { key = it }, Modifier.fillMaxWidth(), label = { Text("Clave de Claude") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            supportingText = { Text(keyStatus) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = key.isNotBlank(), onClick = {
                scope.launch { vm.apiKey.save(key.trim()); key = ""; keyStatus = "Clave guardada" }
            }) { Text("Guardar") }
            TextButton(onClick = { scope.launch { vm.apiKey.clear(); keyStatus = "Sin clave" } }) { Text("Borrar") }
        }

        Button(onClick = {
            scope.launch {
                val r = vm.google.token()
                googleStatus = googleStatusOf(r)
                if (r is AuthResult.NeedsConsent) launcher.launch(IntentSenderRequest.Builder(r.intent.intentSender).build())
            }
        }) { Text("Conectar Google") }
        if (googleStatus.isNotEmpty()) Text(googleStatus)

        var prep by remember(s.prepMinutes) { mutableStateOf(s.prepMinutes.toString()) }
        OutlinedTextField(
            prep,
            {
                prep = it
                it.toIntOrNull()?.takeIf { m -> m in 0..600 }
                    ?.let { m -> scope.launch { vm.settings.update { c -> c.copy(prepMinutes = m) } } }
            },
            Modifier.fillMaxWidth(), label = { Text("Tiempo de preparación (min)") }, singleLine = true,
            isError = prep.toIntOrNull()?.let { it in 0..600 } != true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )

        var limit by remember(s.dailyLimitHours) { mutableStateOf(s.dailyLimitHours.toString()) }
        OutlinedTextField(
            limit,
            {
                limit = it
                it.toIntOrNull()?.takeIf { h -> h in 1..16 }
                    ?.let { h -> scope.launch { vm.settings.update { c -> c.copy(dailyLimitHours = h) } } }
            },
            Modifier.fillMaxWidth(), label = { Text("Límite de horas por día") }, singleLine = true,
            isError = limit.toIntOrNull()?.let { it in 1..16 } != true,
            supportingText = { Text("La pestaña Semana marca los días que lo pasan (1 a 16 h)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )

        TimeRow("Aviso de la noche", s.notifyAt) { t ->
            app.appScope.launch { vm.settings.update { it.copy(notifyAt = t) }; scheduleEvening(context.applicationContext, t) }
        }
        TimeRow("Inicio del día y aviso de la mañana", s.dayStart) { t ->
            app.appScope.launch { vm.settings.update { it.copy(dayStart = t) }; scheduleMorning(context.applicationContext, t) }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Resumen de mails especializado", Modifier.weight(1f))
            Switch(checked = s.mailSummary, onCheckedChange = { v ->
                scope.launch { vm.settings.update { it.copy(mailSummary = v) } }
            })
        }
        if (!s.mailSummary) {
            Text("Las reglas de urgencia solo se aplican con el resumen especializado.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        ThemeRow(s.theme) { t -> scope.launch { vm.settings.update { it.copy(theme = t) } } }

        var model by remember(s.model) { mutableStateOf(s.model) }
        OutlinedTextField(
            model,
            {
                model = it
                if (it.isNotBlank()) scope.launch { vm.settings.update { c -> c.copy(model = it.trim()) } }
            },
            Modifier.fillMaxWidth(), label = { Text("Modelo") }, singleLine = true,
        )

        val lines = usageLines(usage, YearMonth.now())
        Text(lines?.first ?: "Este mes: sin uso")
        lines?.let { Text(it.second, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

        Text("Reglas de urgencia")
        rules.forEach { r ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(r, Modifier.weight(1f))
                TextButton(onClick = { scope.launch { vm.rules.remove(r) } }) { Text("Borrar") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeRow(label: String, value: LocalTime, onAccept: (LocalTime) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value.format(DateTimeFormatter.ofPattern("HH:mm")))
    }
    if (open) {
        val state = rememberTimePickerState(value.hour, value.minute, DateFormat.is24HourFormat(LocalContext.current))
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false; onAccept(LocalTime.of(state.hour, state.minute)) }) { Text("Aceptar") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancelar") } },
            title = { Text(label) },
            text = { TimePicker(state) },
        )
    }
}

private val THEME_LABELS = linkedMapOf(
    ThemeChoice.AUTO to "Según la hora",
    ThemeChoice.MANANA to "Mañana",
    ThemeChoice.MEDIODIA to "Mediodía",
    ThemeChoice.ATARDECER to "Atardecer",
    ThemeChoice.NOCHE to "Noche",
    ThemeChoice.SYSTEM to "Del sistema",
)

@Composable
private fun ThemeRow(value: ThemeChoice, onPick: (ThemeChoice) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = true }.padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Tema")
        Text(THEME_LABELS.getValue(value))
    }
    if (open) {
        // Material You existe desde Android 12.
        val options = THEME_LABELS.keys.filter { it != ThemeChoice.SYSTEM || Build.VERSION.SDK_INT >= 31 }
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Cerrar") } },
            title = { Text("Tema") },
            text = {
                Column {
                    options.forEach { t ->
                        Row(
                            Modifier.fillMaxWidth().selectable(selected = t == value, role = Role.RadioButton) { onPick(t); open = false }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = t == value, onClick = null)
                            Text(THEME_LABELS.getValue(t), Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
        )
    }
}
