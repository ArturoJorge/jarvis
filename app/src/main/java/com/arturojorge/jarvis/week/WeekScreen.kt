package com.arturojorge.jarvis.week

import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import java.time.ZoneId
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.toggleable
import com.arturojorge.jarvis.tasks.TaskItem
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.time.DayOfWeek
import com.arturojorge.jarvis.calendar.CalendarEvent
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayLabels = mapOf(
    DayOfWeek.MONDAY to "Lun", DayOfWeek.TUESDAY to "Mar", DayOfWeek.WEDNESDAY to "Mié", DayOfWeek.THURSDAY to "Jue",
    DayOfWeek.FRIDAY to "Vie", DayOfWeek.SATURDAY to "Sáb", DayOfWeek.SUNDAY to "Dom",
)
private val dayNames = mapOf(
    DayOfWeek.MONDAY to "Lunes", DayOfWeek.TUESDAY to "Martes", DayOfWeek.WEDNESDAY to "Miércoles", DayOfWeek.THURSDAY to "Jueves",
    DayOfWeek.FRIDAY to "Viernes", DayOfWeek.SATURDAY to "Sábado", DayOfWeek.SUNDAY to "Domingo",
)
private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
private val es = Locale.forLanguageTag("es")

private fun fmt(h: Double) = String.format(es, "%.1f", h)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeekScreen(vm: WeekViewModel, onOpenSettings: () -> Unit) {
    val state by vm.state.collectAsState()
    LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose {} }
    val launcher = rememberLauncherForActivityResult(StartIntentSenderForResult()) { vm.refresh() }
    val refreshing by vm.refreshing.collectAsState()
    PullToRefreshBox(refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (val s = state) {
            WeekUiState.Loading -> Text("Cargando…")
            is WeekUiState.Error -> {
                Text(s.message)
                Button(onClick = vm::refresh) { Text("Reintentar") }
            }
            is WeekUiState.NeedsGoogle -> {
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
            is WeekUiState.Ready -> {
                val over = overLimitDays(s.hours, s.limit)
                Text(weekPhrase(s.total, over), style = MaterialTheme.typography.titleLarge)
                val selected by vm.selectedDay.collectAsState()
                WeekMap(s.hours.keys.toList(), s.eventsByDay, selected, vm::select)
                WeekChart(s.hours, s.limit, selected, vm::select)
                DayEvents(selected, s.eventsByDay[selected].orEmpty())
                val taskError by vm.taskError.collectAsState()
                WeekTasks(s.tasks, taskError, vm::complete)
            }
        }
    }
    }
}

// Sale 8dp del padding de la pantalla (queda 8dp por lado) para que cada franja mida >= 48dp en 360dp.
private fun Modifier.bleed() = layout { m, c ->
    val p = m.measure(c.copy(minWidth = c.maxWidth + 16.dp.roundToPx(), maxWidth = c.maxWidth + 16.dp.roundToPx()))
    layout(c.maxWidth, p.height) { p.place(-8.dp.roundToPx(), 0) }
}

@Composable
private fun DayLabel(day: LocalDate, selected: LocalDate) {
    // Marcador no cromático: negrita y subrayado.
    Text(
        dayLabels.getValue(day.dayOfWeek), style = MaterialTheme.typography.labelMedium,
        fontWeight = if (day == selected) FontWeight.Bold else null,
        textDecoration = if (day == selected) TextDecoration.Underline else null,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

/** Mapa de la semana: cuándo estás ocupado, de 7:00 (arriba) a 22:00 (abajo). */
@Composable
private fun WeekMap(days: List<LocalDate>, eventsByDay: Map<LocalDate, List<CalendarEvent>>, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val zone = ZoneId.systemDefault()
    val fill = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val today = LocalDate.now()
    Row(Modifier.bleed().fillMaxWidth().height(240.dp)) {
        days.forEach { day ->
            val blocks = busyBlocks(eventsByDay[day].orEmpty(), day, zone)
            Column(
                Modifier.weight(1f).fillMaxHeight()
                    .clickable(role = Role.Button, onClick = { onSelect(day) })
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${dayNames.getValue(day.dayOfWeek)}: " +
                            if (blocks.isEmpty()) "libre de 7 a 22" else "${blocks.size} bloques ocupados"
                        this.selected = day == selected
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DayLabel(day, selected)
                Canvas(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 3.dp)) {
                    drawRect(track)
                    blocks.forEach { (a, b) ->
                        drawRect(fill, Offset(0f, a * size.height), Size(size.width, (b - a) * size.height))
                    }
                    if (day == today) drawRect(fill, style = Stroke(2.dp.toPx()))
                }
            }
        }
    }
}

/** Horas por día con tu límite: línea punteada en el límite y barras que lo pasan en color de alerta. */
@Composable
private fun WeekChart(hours: Map<LocalDate, Double>, limit: Int, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val top = maxOf(hours.values.max(), limit.toDouble(), 1.0)
    val normal = MaterialTheme.colorScheme.primary
    val alert = MaterialTheme.colorScheme.error
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
    Text("Tu límite: $limit h por día", style = MaterialTheme.typography.labelMedium, color = muted)
    Row(Modifier.bleed().fillMaxWidth().height(180.dp)) {
        hours.forEach { (day, h) ->
            val over = h > limit
            Column(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClick = { onSelect(day) })
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${dayNames.getValue(day.dayOfWeek)}: ${fmt(h)} h" + if (over) ", pasa tu límite" else ""
                        this.selected = day == selected
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(fmt(h), style = MaterialTheme.typography.labelSmall, color = if (over) alert else muted)
                Canvas(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 4.dp)) {
                    val barH = (h / top).toFloat() * size.height
                    drawRect(if (over) alert else normal, Offset(0f, size.height - barH), Size(size.width, barH))
                    // Se dibuja en cada columna a la misma altura: se ve como una sola línea punteada.
                    val y = size.height - (limit / top).toFloat() * size.height
                    drawLine(muted, Offset(-4.dp.toPx(), y), Offset(size.width + 4.dp.toPx(), y), 1.5.dp.toPx(), pathEffect = dash)
                }
                DayLabel(day, selected)
            }
        }
    }
}

@Composable
private fun DayEvents(day: LocalDate, events: List<CalendarEvent>) {
    Text("${dayNames.getValue(day.dayOfWeek)} ${day.dayOfMonth}/${day.monthValue}", style = MaterialTheme.typography.titleMedium)
    if (events.isEmpty()) Text("No tienes eventos este día")
    events.forEach {
        Text(
            if (it.allDay) "Todo el día · ${it.title}"
            else "${it.start!!.format(hhmm)}–${it.end!!.format(hhmm)} ${it.title}",
        )
    }
}

private val dueFormat = DateTimeFormatter.ofPattern("EEE d/M", es)

@Composable
private fun WeekTasks(section: TasksSection, error: String?, onComplete: (TaskItem) -> Unit) {
    Text("Entregas de la semana", style = MaterialTheme.typography.titleMedium)
    when (section) {
        TasksSection.Failed -> Text("No pude cargar tus entregas")
        is TasksSection.Loaded -> {
            if (section.items.isEmpty()) Text("No tienes entregas esta semana")
            val today = LocalDate.now()
            section.items.forEach { t ->
                val late = t.due < today
                // Toda la fila es la casilla: área táctil grande y TalkBack lee el título junto al estado.
                Row(
                    Modifier.fillMaxWidth().toggleable(value = false, role = Role.Checkbox, onValueChange = { onComplete(t) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = false, onCheckedChange = null)
                    Text((if (late) "⚠ " else "") + t.title, Modifier.weight(1f))
                    Text(t.due.format(dueFormat) + if (late) " · atrasada" else "", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}
