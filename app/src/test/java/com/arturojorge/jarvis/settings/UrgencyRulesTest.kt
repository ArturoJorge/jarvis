package com.arturojorge.jarvis.settings

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class UrgencyRulesTest {
    private val ds = inMemoryDataStore()

    @Test fun add_trims_and_dedupes() = runTest {
        val store = UrgencyRulesStore(ds)
        store.add(" Facultad urgente ")
        store.add("facultad urgente")
        assertEquals(listOf("Facultad urgente"), store.rules.first())
    }

    @Test fun blank_rule_ignored() = runTest {
        val store = UrgencyRulesStore(ds)
        store.add("  ")
        assertTrue(store.rules.first().isEmpty())
    }

    @Test fun remove_deletes_rule() = runTest {
        val store = UrgencyRulesStore(ds)
        store.add("a")
        store.add("b")
        store.remove("a")
        assertEquals(listOf("b"), store.rules.first())
    }

    @Test fun settings_defaults() = runTest {
        assertEquals(
            Settings(60, LocalTime.of(20, 0), LocalTime.of(6, 0), "claude-haiku-5-5"),
            SettingsStore(ds).settings.first(),
        )
    }
}
