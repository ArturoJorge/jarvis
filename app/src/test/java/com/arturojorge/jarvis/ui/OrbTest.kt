package com.arturojorge.jarvis.ui

import kotlin.math.PI
import kotlin.math.abs
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

class OrbTest {
    @Test fun no_energy_is_a_circle() = (0 until 36).forEach { assertEquals(1f, orbRadius(it * 0.17f, 3f, 0f), 1e-6f) }
    @Test fun deformation_is_bounded() = (0 until 360).forEach { assertTrue(abs(orbRadius(it * 0.0175f, 7.3f, 1f) - 1f) <= 0.08f + 1e-6f) }
    @Test fun energy_is_clamped() = assertEquals(orbRadius(1f, 2f, 1f), orbRadius(1f, 2f, 5f), 1e-6f)
    @Test fun shape_closes() = assertEquals(orbRadius(0f, 1f, 1f), orbRadius((2 * PI).toFloat(), 1f, 1f), 1e-4f)
    @Test fun breath_stays_within_3_percent() = (0 until 80).forEach { assertTrue(abs(breathScale(it * 0.1f) - 1f) <= 0.03f + 1e-6f) }
    @Test fun descriptions() = assertEquals("Jarvis está respondiendo", orbDescription(OrbState.ANSWERING))
    @Test fun state_from_chat() {
        assertEquals(OrbState.IDLE, orbState(false, null))
        assertEquals(OrbState.THINKING, orbState(true, null))
        assertEquals(OrbState.ANSWERING, orbState(true, "x"))
        assertEquals(OrbState.IDLE, orbState(false, "x"))
    }
    @Test fun listening_wins() {
        assertEquals(OrbState.LISTENING, orbState(busy = true, live = "x", listening = true))
        assertEquals(OrbState.LISTENING, orbState(false, null, true))
    }
    @Test fun path_data_shape() {
        val d = orbPathData(54f, 54f, 24f, 0f, points = 4)
        assertEquals("M78.00,54.00 L54.00,78.00 L30.00,54.00 L54.00,30.00 Z", d)
    }

    @Test fun listening_grows_with_voice() {
        assertEquals(1f, listeningScale(0f), 1e-6f)
        assertEquals(1.3f, listeningScale(1f), 1e-6f)
        assertEquals(1.3f, listeningScale(4f), 1e-6f)
        assertEquals(0.4f, listeningEnergy(0f), 1e-6f)
        assertEquals(1f, listeningEnergy(1f), 1e-6f)
    }
}
