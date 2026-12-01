package com.arturojorge.jarvis.ui.theme

import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.pow

/** Periodos del día con su hora de inicio; el tema sale de acá. */
enum class Period(val start: LocalTime) {
    MANANA(LocalTime.of(6, 0)),
    MEDIODIA(LocalTime.of(12, 0)),
    ATARDECER(LocalTime.of(17, 0)),
    NOCHE(LocalTime.of(21, 0)),
}

fun periodAt(t: LocalTime): Period = Period.entries.lastOrNull { t >= it.start } ?: Period.NOCHE

/** Próximo instante en que cambia el periodo (para el temporizador del tema). */
fun nextChange(now: LocalDateTime): LocalDateTime {
    val today = Period.entries.map { now.toLocalDate().atTime(it.start) }.firstOrNull { it > now }
    return today ?: now.toLocalDate().plusDays(1).atTime(Period.MANANA.start)
}

/** Los 6 roles del diseño de UX/UI, como ARGB. Un color siempre significa lo mismo en los 4 temas. */
data class Palette(val background: Int, val surface: Int, val text: Int, val secondary: Int, val accent: Int, val alert: Int, val dark: Boolean)

// Acento de Mañana y Mediodía y alerta de Mañana, un poco más oscuros que en el borrador para llegar a WCAG AA como texto.
val PALETTES: Map<Period, Palette> = mapOf(
    Period.MANANA to Palette(0xFFEEF3F6.toInt(), 0xFFFFFFFF.toInt(), 0xFF1D2B36.toInt(), 0xFF5F6E7A.toInt(), 0xFF2F6ABA.toInt(), 0xFFC43E0B.toInt(), false),
    Period.MEDIODIA to Palette(0xFFF4F5F0.toInt(), 0xFFFFFFFF.toInt(), 0xFF1A1F1C.toInt(), 0xFF5A615C.toInt(), 0xFF1B7A50.toInt(), 0xFFC8341C.toInt(), false),
    Period.ATARDECER to Palette(0xFF2A1E2B.toInt(), 0xFF3A2A3A.toInt(), 0xFFF3E7EC.toInt(), 0xFFB39BA8.toInt(), 0xFFF0A66B.toInt(), 0xFFFF6B6B.toInt(), true),
    Period.NOCHE to Palette(0xFF12182A.toInt(), 0xFF1C2438.toInt(), 0xFFE3E8F4.toInt(), 0xFF8A94AB.toInt(), 0xFF8FA8FF.toInt(), 0xFFFF9E7A.toInt(), true),
)

private fun luminance(argb: Int): Double {
    fun ch(shift: Int): Double {
        val c = ((argb shr shift) and 0xFF) / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
}

/** Relación de contraste WCAG 2.x entre dos colores opacos. */
fun contrast(a: Int, b: Int): Double {
    val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
    return (hi + 0.05) / (lo + 0.05)
}
