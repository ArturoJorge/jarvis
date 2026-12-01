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
            OrbState.LISTENING -> level
        }
        energy.animateTo(target, tween(400))
    }
    LaunchedEffect(level) { if (motion && state == OrbState.LISTENING) energy.snapTo(level) }
    LaunchedEffect(pulses) {
        if (motion && state == OrbState.ANSWERING) {
            energy.snapTo(PULSE_ENERGY)
            energy.animateTo(ANSWERING_ENERGY, tween(300))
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
        // Deja sitio al halo (1,25×) y a la deformación (+8 %) dentro del lienzo.
        val base = min(size.width, size.height) / 2f / 1.25f / 1.08f
        val breath = if (motion) breathScale(time) else 1f
        val path = Path()
        for (i in 0 until POINTS) {
            val angle = 2f * PI.toFloat() * i / POINTS
            val r = orbRadius(angle, time, energy.value) * breath * base
            val x = center.x + r * cos(angle)
            val y = center.y + r * sin(angle)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawCircle(color.copy(alpha = 0.15f), radius = base * breath * 1.25f, center = center)
        drawPath(path, color)
    }
}
