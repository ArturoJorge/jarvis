package com.arturojorge.jarvis.tomorrow

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.arturojorge.jarvis.calendar.CalendarEvent
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.sin

private val FIRST_HOUR = LocalTime.of(6, 0)
private const val SLOT_MINUTES = 15L
private const val SLOTS = 72 // 6:00 a 24:00
private const val MAX_STACK = 3f

/** Altura de la línea en cada tramo de 15 min (0..1): eventos con hora que se superponen, hasta 3. */
fun dayProfile(events: List<CalendarEvent>, day: LocalDate, zone: ZoneId): List<Float> {
    val origin = day.atTime(FIRST_HOUR).atZone(zone)
    val timed = events.filter { !it.allDay && it.start != null && it.end != null }
    return List(SLOTS) { i ->
        val from = origin.plusMinutes(SLOT_MINUTES * i)
        val to = from.plusMinutes(SLOT_MINUTES)
        timed.count { it.start!! < to && it.end!! > from }.coerceAtMost(MAX_STACK.toInt()) / MAX_STACK
    }
}

private val hm = DateTimeFormatter.ofPattern("H:mm")

/** Para TalkBack: "Hoy: 2 eventos, de 9:00 a 18:00". */
fun lineDescription(label: String, events: List<CalendarEvent>): String {
    val timed = events.filter { !it.allDay && it.start != null && it.end != null }
    if (timed.isEmpty()) return "$label: sin eventos con hora"
    val n = timed.size
    return "$label: $n ${if (n == 1) "evento" else "eventos"}, de ${timed.minOf { it.start!! }.format(hm)} a ${timed.maxOf { it.end!! }.format(hm)}"
}

/** Posición de "ahora" en la línea (0..1), o null si está fuera de 6:00–24:00. */
fun nowFraction(now: ZonedDateTime): Float? {
    val minutes = Duration.between(FIRST_HOUR, now.toLocalTime()).toMinutes()
    return if (minutes < 0) null else (minutes / (SLOTS * SLOT_MINUTES).toFloat()).coerceAtMost(1f)
}

/**
 * La línea del día: mesetas donde hay eventos. Mientras [active] (Claude respondiendo) ondula a ritmo fijo y al terminar
 * vuelve despacio a la forma del día. Con las animaciones del sistema desactivadas no ondula.
 */
@Composable
fun DayLine(profile: List<Float>, now: Float?, active: Boolean, description: String, modifier: Modifier = Modifier, labels: Boolean = true) {
    val context = LocalContext.current
    val motion = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
    val amplitude = remember { Animatable(0f) }
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active, motion) {
        if (!motion) { amplitude.snapTo(0f); return@LaunchedEffect }
        amplitude.animateTo(if (active) 1f else 0f, tween(if (active) 600 else 1500))
    }
    LaunchedEffect(active, motion) {
        if (!motion) return@LaunchedEffect
        var last = 0L
        // Avanza la fase mientras quede amplitud; se detiene cuando la línea volvió a la forma del día.
        while (active || amplitude.value > 0.001f) {
            withFrameNanos { t ->
                if (last != 0L) phase += (t - last) / 1e9f * 2f * PI.toFloat() * 0.8f
                last = t
            }
        }
    }
    val line = MaterialTheme.colorScheme.primary
    val alert = MaterialTheme.colorScheme.error
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = muted)
    val measurer = rememberTextMeasurer()
    Canvas(modifier.semantics { contentDescription = description }) {
        val labelSpace = if (labels) 16.dp.toPx() else 0f
        val bottom = size.height - labelSpace - 2.dp.toPx()
        val plateau = bottom - 4.dp.toPx()
        val step = size.width / profile.size
        val wave = 6.dp.toPx() * amplitude.value
        val path = Path()
        profile.forEachIndexed { i, level ->
            val x0 = i * step
            // Cada tramo se dibuja en 4 puntos para que la onda se vea continua sobre las mesetas.
            for (k in 0..3) {
                val x = x0 + step * k / 3f
                val y = bottom - level * plateau + wave * sin(x / size.width * 6f * PI.toFloat() + phase)
                if (i == 0 && k == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        drawPath(path, line, style = Stroke(width = 3.dp.toPx()))
        now?.let { f -> drawLine(alert, Offset(f * size.width, 0f), Offset(f * size.width, bottom), strokeWidth = 2.dp.toPx()) }
        if (labels) {
            listOf(0f to "6", 1f / 3 to "12", 2f / 3 to "18", 1f to "24").forEach { (f, t) ->
                val m = measurer.measure(t, labelStyle)
                val x = (f * size.width - m.size.width / 2f).coerceIn(0f, size.width - m.size.width)
                drawText(m, topLeft = Offset(x, size.height - m.size.height))
            }
        }
    }
}
