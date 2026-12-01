package com.arturojorge.jarvis.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreTest {
    @Test fun mail_summary_defaults_off_and_persists_on() = runTest {
        val store = SettingsStore(inMemoryDataStore())
        assertFalse(store.settings.first().mailSummary)
        store.update { it.copy(mailSummary = true) }
        assertTrue(store.settings.first().mailSummary)
    }

    @Test fun old_morning_mails_key_is_ignored() = runTest {
        val ds = inMemoryDataStore()
        ds.edit { it[booleanPreferencesKey("morning_mails")] = true }
        assertFalse(SettingsStore(ds).settings.first().mailSummary)
    }

    @Test fun theme_defaults_to_auto_and_persists() = runTest {
        val store = SettingsStore(inMemoryDataStore())
        assertEquals(ThemeChoice.AUTO, store.settings.first().theme)
        store.update { it.copy(theme = ThemeChoice.NOCHE) }
        assertEquals(ThemeChoice.NOCHE, store.settings.first().theme)
    }

    @Test fun unknown_theme_falls_back_to_auto() = runTest {
        val ds = inMemoryDataStore()
        ds.edit { it[stringPreferencesKey("theme")] = "NEON" }
        assertEquals(ThemeChoice.AUTO, SettingsStore(ds).settings.first().theme)
    }

    @Test fun daily_limit_defaults_to_six_and_persists() = runTest {
        val store = SettingsStore(inMemoryDataStore())
        assertEquals(6, store.settings.first().dailyLimitHours)
        store.update { it.copy(dailyLimitHours = 8) }
        assertEquals(8, store.settings.first().dailyLimitHours)
    }
}
