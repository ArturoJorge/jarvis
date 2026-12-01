package com.arturojorge.jarvis.ui.theme

import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodTest {
    @Test fun boundaries() {
        assertEquals(Period.NOCHE, periodAt(LocalTime.of(5, 59)))
        assertEquals(Period.MANANA, periodAt(LocalTime.of(6, 0)))
        assertEquals(Period.MANANA, periodAt(LocalTime.of(11, 59)))
        assertEquals(Period.MEDIODIA, periodAt(LocalTime.of(12, 0)))
        assertEquals(Period.ATARDECER, periodAt(LocalTime.of(17, 0)))
        assertEquals(Period.NOCHE, periodAt(LocalTime.of(21, 0)))
        assertEquals(Period.NOCHE, periodAt(LocalTime.MIDNIGHT))
    }

    @Test fun next_change_same_day_and_after_midnight() {
        assertEquals(LocalDateTime.of(2026, 12, 3, 12, 0), nextChange(LocalDateTime.of(2026, 12, 3, 9, 30)))
        assertEquals(LocalDateTime.of(2026, 12, 4, 6, 0), nextChange(LocalDateTime.of(2026, 12, 3, 22, 0)))
        assertEquals(LocalDateTime.of(2026, 12, 3, 6, 0), nextChange(LocalDateTime.of(2026, 12, 3, 2, 0)))
        assertEquals(LocalDateTime.of(2026, 12, 3, 17, 0), nextChange(LocalDateTime.of(2026, 12, 3, 12, 0)))
    }

    // WCAG AA para texto normal: si alguien cambia un color, este test avisa.
    @Test fun every_text_role_meets_aa_on_background_and_surface() {
        PALETTES.forEach { (period, p) ->
            listOf("texto" to p.text, "secundario" to p.secondary, "acento" to p.accent, "alerta" to p.alert).forEach { (role, c) ->
                listOf("fondo" to p.background, "superficie" to p.surface).forEach { (on, bg) ->
                    val r = contrast(c, bg)
                    assertTrue("$period $role sobre $on: %.2f".format(r), r >= 4.5)
                }
            }
        }
    }

    @Test fun contrast_black_on_white_is_21() = assertEquals(21.0, contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
}
