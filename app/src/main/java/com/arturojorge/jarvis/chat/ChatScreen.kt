package com.arturojorge.jarvis.chat

import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.res.painterResource
import com.arturojorge.jarvis.R
import com.arturojorge.jarvis.voice.VoiceInput
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

private val dayFormat = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es"))
private val DAY_CHIPS = listOf("L", "M", "M", "J", "V", "S", "D")

/** La conversación: mensajes y tarjetas. Se muestra expandida dentro del inicio. */
@Composable
fun ChatConversation(vm: ChatViewModel, modifier: Modifier = Modifier) {
    val items by vm.items.collectAsState()
    val live by vm.live.collectAsState()
    val list = rememberLazyListState()
    val count = items.size + if (live != null) 1 else 0
    // Offset enorme: LazyList lo recorta y deja el final del último ítem visible; no pelea con el dedo del usuario.
    LaunchedEffect(count, live) { if (count > 0 && !list.isScrollInProgress) list.scrollToItem(count - 1, Int.MAX_VALUE) }
    Column(modifier) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items) { item ->
                Column(Modifier.padding(horizontal = 16.dp)) {
                    when (item) {
                        is ChatItem.User -> Text(item.text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                        is ChatItem.Assistant -> Text(item.text)
                        is ChatItem.ErrorNote -> Text(item.text, color = MaterialTheme.colorScheme.error)
                        is ChatItem.RuleSaved -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Guardé: ${item.rule}", Modifier.weight(1f))
                            TextButton(onClick = { vm.undoRule(item) }) { Text("Deshacer") }
                        }
                        is ChatItem.ProposalCard -> ProposalCardView(item, vm)
                    }
                }
            }
            live?.let { text -> item { Text(text, Modifier.padding(horizontal = 16.dp)) } }
        }
    }
}

/** Caja fija abajo del inicio, con micrófono si [voice] está disponible. */
@Composable
fun ChatInput(vm: ChatViewModel, voice: VoiceInput?, onMic: () -> Unit, onSent: () -> Unit) {
    val busy by vm.busy.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    val listening = voice?.listening == true
    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            if (listening) voice.partial else input, { input = it }, Modifier.weight(1f),
            readOnly = listening, placeholder = { Text("Pregúntale a Jarvis") },
        )
        if (voice != null && voice.available) {
            IconButton(onClick = onMic, enabled = listening || !busy, modifier = Modifier.size(48.dp)) {
                Icon(
                    painterResource(R.drawable.ic_mic), contentDescription = if (listening) "Dejar de escuchar" else "Hablar",
                    tint = if (listening) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
            }
        }
        IconButton(
            onClick = { vm.send(input); input = ""; onSent() },
            enabled = !busy && !listening && input.isNotBlank(),
            modifier = Modifier.size(48.dp),
        ) {
            Icon(Icons.Default.Send, contentDescription = "Enviar")
        }
    }
}

@Composable
private fun ProposalCardView(card: ChatItem.ProposalCard, vm: ChatViewModel) {
    val p = card.proposal
    var editing by remember(card) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (editing) {
                when (p) {
                    is EventProposal -> EditForm(p, onCancel = { editing = false }) { vm.edit(card, it) }
                    is TaskProposal -> TaskEditForm(p, onCancel = { editing = false }) { vm.edit(card, it) }
                    is EventChangeProposal -> EditForm(p.updated, lockDate = p.fromToday, allowRepeat = false, onCancel = { editing = false }) { vm.edit(card, p.copy(updated = it)) }
                    is EventDeleteProposal -> Unit // el borrado no se edita
                }
                return@Column
            }
            when (p) {
                is TaskProposal -> {
                    Text("Entrega", style = MaterialTheme.typography.labelLarge)
                    Text(p.title, style = MaterialTheme.typography.titleMedium)
                    Text(p.due.format(dayFormat))
                    p.notes?.let { Text(it) }
                }
                is EventProposal -> EventSummary(p)
                is EventChangeProposal -> {
                    Text(changeSummary(p))
                    if (p.fromToday) Text("Las fechas pasadas no cambian.")
                }
                is EventDeleteProposal -> {
                    Text(deleteSummary(p))
                    if (p.fromToday) Text("Las fechas pasadas no cambian.")
                }
            }
            when (card.status) {
                CardStatus.CONFIRMED -> Text(
                    when (p) {
                        is TaskProposal -> "Agregada a tus tareas ✓"
                        is EventChangeProposal -> "Cambiado en tu calendario ✓"
                        is EventDeleteProposal -> "Borrado de tu calendario ✓"
                        is EventProposal -> "Agregado a tu calendario ✓"
                    },
                )
                CardStatus.DISCARDED -> Text("Descartado")
                CardStatus.PENDING, CardStatus.SAVING -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val enabled = card.status == CardStatus.PENDING
                    Button(onClick = { vm.confirm(card) }, enabled = enabled) { Text("Confirmar") }
                    if (p !is EventDeleteProposal) OutlinedButton(onClick = { editing = true }, enabled = enabled) { Text("Editar") }
                    TextButton(onClick = { vm.discard(card) }, enabled = enabled) { Text("Descartar") }
                }
            }
        }
    }
}


@Composable
private fun EventSummary(p: EventProposal) {
    val r = p.repeat
    if (r != null) {
        Text(repeatLabel(r.days))
        Text(if (p.allDay) "Todo el día" else "${p.start} – ${p.end}")
        Text("Del ${p.date.format(shortDay)} al ${r.until.format(shortDay)}")
    } else {
        Text(p.date.format(dayFormat))
        Text(if (p.allDay) "Todo el día" else "${p.start} – ${p.end}")
    }
    Text(p.title, style = MaterialTheme.typography.titleMedium)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditForm(p: EventProposal, lockDate: Boolean = false, allowRepeat: Boolean = true, onCancel: () -> Unit, onSave: (EventProposal) -> Unit) {
    var title by remember { mutableStateOf(p.title) }
    var date by remember { mutableStateOf(p.date.toString()) }
    var start by remember { mutableStateOf(p.start?.toString().orEmpty()) }
    var end by remember { mutableStateOf(p.end?.toString().orEmpty()) }
    var allDay by remember { mutableStateOf(p.allDay) }
    var repeats by remember { mutableStateOf(p.repeat != null) }
    var days by remember { mutableStateOf(p.repeat?.days ?: setOf(p.date.dayOfWeek)) }
    var until by remember { mutableStateOf(p.repeat?.until?.toString().orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    OutlinedTextField(title, { title = it }, label = { Text("Título") })
    if (!lockDate) {
        OutlinedTextField(date, { date = it }, label = { Text("Fecha (aaaa-mm-dd)") })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Todo el día", Modifier.weight(1f))
            Switch(allDay, { allDay = it })
        }
    }
    if (!allDay) {
        OutlinedTextField(start, { start = it }, label = { Text("Inicio (HH:mm)") })
        OutlinedTextField(end, { end = it }, label = { Text("Fin (HH:mm)") })
    }
    if (allowRepeat) Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Se repite", Modifier.weight(1f))
        Switch(repeats, { repeats = it })
    }
    if (repeats && allowRepeat) {
        // FlowRow: siete chips no entran en una fila en teléfonos angostos.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DayOfWeek.entries.forEach { d ->
                FilterChip(
                    // Dos chips dicen "M": TalkBack lee el nombre completo del día.
                    modifier = Modifier.semantics { contentDescription = d.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("es")) },
                    selected = d in days,
                    onClick = { days = if (d in days) days - d else days + d },
                    label = { Text(DAY_CHIPS[d.value - 1]) },
                )
            }
        }
        OutlinedTextField(until, { until = it }, label = { Text("Hasta (aaaa-mm-dd)") })
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            // Mismas reglas que las propuestas de Claude; no llama a Claude.
            val json = buildJsonObject {
                put("titulo", JsonPrimitive(title))
                put("todo_el_dia", JsonPrimitive(allDay))
                put("fecha", JsonPrimitive(date))
                put("inicio", JsonPrimitive(start))
                put("fin", JsonPrimitive(end))
                p.description?.let { put("descripcion", JsonPrimitive(it)) }
                if (repeats) {
                    put("dias", JsonArray(days.sorted().map { JsonPrimitive(dayName(it)) }))
                    put("hasta", JsonPrimitive(until))
                }
            }
            parseEventProposal(json).fold({ onSave(it); onCancel() }, { error = it.message })
        }) { Text("Guardar") }
        TextButton(onClick = onCancel) { Text("Cancelar") }
    }
}

@Composable
private fun TaskEditForm(p: TaskProposal, onCancel: () -> Unit, onSave: (TaskProposal) -> Unit) {
    var title by remember { mutableStateOf(p.title) }
    var date by remember { mutableStateOf(p.due.toString()) }
    var notes by remember { mutableStateOf(p.notes.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    OutlinedTextField(title, { title = it }, label = { Text("Título") })
    OutlinedTextField(date, { date = it }, label = { Text("Entrega (aaaa-mm-dd)") })
    OutlinedTextField(notes, { notes = it }, label = { Text("Notas") })
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            // Mismas reglas que las propuestas de Claude; no llama a Claude.
            val json = buildJsonObject {
                put("titulo", JsonPrimitive(title))
                put("fecha", JsonPrimitive(date))
                put("notas", JsonPrimitive(notes))
            }
            parseTaskProposal(json).fold({ onSave(it); onCancel() }, { error = it.message })
        }) { Text("Guardar") }
        TextButton(onClick = onCancel) { Text("Cancelar") }
    }
}
