package com.arturojorge.jarvis.settings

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
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.arturojorge.jarvis.google.AuthResult
import java.time.LocalTime
import kotlinx.coroutines.launch

private val HHMM = Regex("""\d{2}:\d{2}""")

private fun parseTime(s: String): LocalTime? =
    if (HHMM.matches(s)) runCatching { LocalTime.parse(s) }.getOrNull() else null

private fun googleStatusOf(r: AuthResult) = when (r) {
    is AuthResult.Token -> "Google conectado"
    is AuthResult.NeedsConsent -> "Esperando autorización…"
    is AuthResult.Failed -> "No se pudo conectar: ${r.cause.message ?: "error desconocido"}"
}

@Composable
fun SettingsScreen(vm: SettingsViewModel) {
    val scope = rememberCoroutineScope()
    val s by vm.settings.settings.collectAsState(Settings())
    val rules by vm.rules.rules.collectAsState(emptyList())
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

        TimeField("Hora del aviso (HH:mm)", s.notifyAt) { t -> scope.launch { vm.settings.update { it.copy(notifyAt = t) } } }
        TimeField("Hora de inicio del día (HH:mm)", s.dayStart) { t -> scope.launch { vm.settings.update { it.copy(dayStart = t) } } }

        var model by remember(s.model) { mutableStateOf(s.model) }
        OutlinedTextField(
            model,
            {
                model = it
                if (it.isNotBlank()) scope.launch { vm.settings.update { c -> c.copy(model = it.trim()) } }
            },
            Modifier.fillMaxWidth(), label = { Text("Modelo") }, singleLine = true,
        )

        Text("Reglas de urgencia")
        rules.forEach { r ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(r, Modifier.weight(1f))
                TextButton(onClick = { scope.launch { vm.rules.remove(r) } }) { Text("Borrar") }
            }
        }
    }
}

@Composable
private fun TimeField(label: String, value: LocalTime, onValid: (LocalTime) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        text, { text = it; parseTime(it)?.let(onValid) }, Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true, isError = parseTime(text) == null,
    )
}
