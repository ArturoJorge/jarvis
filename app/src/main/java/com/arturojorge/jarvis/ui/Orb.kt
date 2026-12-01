package com.arturojorge.jarvis.ui

import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class OrbState { IDLE, THINKING, ANSWERING, LISTENING }

const val IDLE_ENERGY = 0.3f
const val THINKING_ENERGY = 0.6f
const val ANSWERING_ENERGY = 0.45f
const val PULSE_ENERGY = 1f

/** Escuchando: el círculo crece hasta un 30 % y se agita más cuanto más fuerte hablas ([level] 0..1). */
fun listeningScale(level: Float): Float = 1f + 0.3f * level.coerceIn(0f, 1f)
fun listeningEnergy(level: Float): Float = 0.4f + 0.6f * level.coerceIn(0f, 1f)

/** Multiplicador del radio en [angle]; sin energía es un círculo exacto. */
fun orbRadius(angle: Float, time: Float, energy: Float): Float {
    val e = energy.coerceIn(0f, 1f)
    return 1f + e * 0.08f * (0.6f * sin(3f * angle + 1.3f * time) + 0.4f * sin(5f * angle - 0.9f * time))
}

/** Respiración suave: ciclo de 4 s, ±3 %. */
fun breathScale(time: Float): Float = 1f + 0.03f * sin((2 * PI).toFloat() * time / 4f)

fun orbDescription(state: OrbState): String = when (state) {
    OrbState.IDLE -> "Jarvis"
    OrbState.THINKING -> "Jarvis está pensando"
    OrbState.ANSWERING -> "Jarvis está respondiendo"
    OrbState.LISTENING -> "Jarvis está escuchando"
}

/** `pathData` de vector Android (M … L … Z) de la forma del círculo en time = 0. */
fun orbPathData(cx: Float, cy: Float, r: Float, energy: Float, points: Int = 48): String =
    (0 until points).joinToString(" ", postfix = " Z") { i ->
        val angle = (2 * PI).toFloat() * i / points
        val m = orbRadius(angle, 0f, energy)
        val x = fmt(cx + r * m * cos(angle))
        val y = fmt(cy + r * m * sin(angle))
        (if (i == 0) "M" else "L") + "$x,$y"
    }

private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v).let { if (it == "-0.00") "0.00" else it }

/** Estado del círculo: escuchando manda; si no, según el chat. */
fun orbState(busy: Boolean, live: String?, listening: Boolean = false): OrbState = when {
    listening -> OrbState.LISTENING
    !busy -> OrbState.IDLE
    live == null -> OrbState.THINKING
    else -> OrbState.ANSWERING
}
