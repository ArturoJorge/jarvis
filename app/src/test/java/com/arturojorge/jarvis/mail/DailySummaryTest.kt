package com.arturojorge.jarvis.mail

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.arturojorge.jarvis.settings.SettingsStore
import com.arturojorge.jarvis.settings.inMemoryDataStore
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailySummaryTest {
    private val now = ZonedDateTime.parse("2026-12-03T06:00:00-03:00")
    private val daily = DailySummary(
        MailSummary("Todo tranquilo", listOf(MailVerdict("m1", "Factura", true, "vence hoy"))),
        listOf(SavedMail("m1", "t1", "ana@x.com", "Factura")),
        "2026-12-03T06:00-03:00",
    )

    @Test fun store_round_trip() = runTest {
        val store = DailySummaryStore(inMemoryDataStore())
        assertNull(store.load())
        store.save(daily)
        assertEquals(daily, store.load())
    }

    @Test fun corrupt_json_loads_as_null() = runTest {
        val ds = inMemoryDataStore()
        ds.edit { it[stringPreferencesKey("daily")] = "{no es json" }
        assertNull(DailySummaryStore(ds).load())
    }

    @Test fun old_format_json_loads_as_null() = runTest {
        val ds = inMemoryDataStore()
        ds.edit { it[stringPreferencesKey("daily")] = "{}" }
        assertNull(DailySummaryStore(ds).load())
    }

    @Test fun malformed_date_loads_as_null() = runTest {
        val ds = inMemoryDataStore()
        DailySummaryStore(ds).save(daily.copy(generatedAt = "ayer"))
        assertNull(DailySummaryStore(ds).load())
    }

    @Test fun empty_inbox_returns_null_without_claude() = runTest {
        val summarizer = MailSummarizer({ error("no se debe llamar a Claude") }, SettingsStore(inMemoryDataStore()))
        val store = DailySummaryStore(inMemoryDataStore())
        assertNull(generateDailySummary({ emptyList() }, summarizer, emptyList(), store, now))
        assertNull(store.load())
    }
}
