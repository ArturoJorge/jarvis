package com.arturojorge.jarvis.settings

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsStoreTest {
    @Test fun morning_mails_defaults_on_and_persists_off() = runTest {
        val store = SettingsStore(inMemoryDataStore())
        assertTrue(store.settings.first().morningMails)
        store.update { it.copy(morningMails = false) }
        assertFalse(store.settings.first().morningMails)
    }
}
