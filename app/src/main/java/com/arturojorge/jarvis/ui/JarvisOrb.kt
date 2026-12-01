package com.arturojorge.jarvis.ui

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val POINTS = 64

/**
 * El círculo de Jarvis: respira siempre y se deforma según la energía del [state]. En ANSWERING cada cambio de [pulses]
 * lo agita. Con las animaciones del sistema desactivadas queda un círculo fijo.
 */
@Composable
fun JarvisOrb(state: OrbState, pulses: Long, modifier: Modifier = Modifier, level: Float = 0f) {
    val context = LocalContext.current
    val motion = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
    val energy = remember { Animatable(IDLE_ENERGY) }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state, motion) {
        if (!motion) return@LaunchedEffect
        val target = when (state) {
            OrbState.IDLE -> IDLE_ENERGY
            OrbState.THINKING -> THINKING_ENERGY
            OrbState.ANSWERING -> ANSWERING_ENERGY
            OrbState.LISTENING -> listeningEnergy(0f)
        }
        energy.animateTo(target, tween(400))
    }
    // El volumen llega a saltos (~10 por segundo): se suaviza para que el tamaño no tiemble.
    val voice = remember { Animatable(0f) }
    LaunchedEffect(level, state, motion) { voice.animateTo(if (motion && state == OrbState.LISTENING) level else 0f, tween(120)) }
    LaunchedEffect(pulses) {
        if (motion && (state == OrbState.ANSWERING || state == OrbState.LISTENING)) {
            energy.snapTo(PULSE_ENERGY)
            energy.animateTo(if (state == OrbState.LISTENING) listeningEnergy(0f) else ANSWERING_ENERGY, tween(300))
        }
    }
    LaunchedEffect(motion) {
        if (!motion) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { t ->
                if (last != 0L) time += (t - last) / 1e9f
                last = t
            }
        }
    }
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier.semantics { contentDescription = orbDescription(state) }) {
        val center = Offset(size.width / 2f, size.height / 2f)
        // Deja sitio al halo (1,25×) y a la deformación (+8 %); al escuchar crece y puede salir del lienzo (no se recorta).
        val base = min(size.width, size.height) / 2f / 1.25f / 1.08f
        val breath = (if (motion) breathScale(time) else 1f) * listeningScale(voice.value)
        val e = if (state == OrbState.LISTENING) max(energy.value, listeningEnergy(voice.value)) else energy.value
        val path = Path()
        for (i in 0 until POINTS) {
            val angle = 2f * PI.toFloat() * i / POINTS
            val r = orbRadius(angle, time, e) * breath * base
            val x = center.x + r * cos(angle)
            val y = center.y + r * sin(angle)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawCircle(color.copy(alpha = 0.15f), radius = base * breath * 1.25f, center = center)
        drawPath(path, color)
    }
}
