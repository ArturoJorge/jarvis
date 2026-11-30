package com.arturojorge.jarvis.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class UrgencyRulesTest {
    // En memoria: el DataStore con archivo falla en Windows al reescribir (renameTo no sobrescribe).
    private val ds = object : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
            transform(state.value).also { state.value = it }
    }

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
            Settings(60, LocalTime.of(20, 0), LocalTime.of(6, 0), "claude-opus-5-5"),
            SettingsStore(ds).settings.first(),
        )
    }
}
