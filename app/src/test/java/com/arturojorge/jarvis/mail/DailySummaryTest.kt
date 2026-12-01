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

    private fun mail(i: Int, unread: Boolean = false) =
        MailItem("m$i", "t$i", "ana", "s$i", now.minusMinutes(i.toLong()), "", unread)

    @Test fun simple_daily_is_null_for_empty_inbox() = assertNull(simpleDaily(emptyList(), now))

    @Test fun simple_daily_sorts_newest_first_and_caps_at_50() {
        val d = simpleDaily((0 until 60).map { mail(it, unread = it == 0) }.shuffled(), now)!!
        assertEquals(50, d.mails.size)
        assertEquals("m0", d.mails.first().id)
        assertEquals(true, d.mails.first().unread)
        assertEquals("", d.summary.resumenGeneral)
    }

    @Test fun blank_subject_gets_placeholder() {
        assertEquals("(sin asunto)", subjectOrPlaceholder("  "))
        assertEquals("hola", subjectOrPlaceholder("hola"))
    }

    @Test fun empty_inbox_returns_null_without_claude() = runTest {
        val summarizer = MailSummarizer({ error("no se debe llamar a Claude") }, SettingsStore(inMemoryDataStore()))
        val store = DailySummaryStore(inMemoryDataStore())
        assertNull(generateDailySummary({ emptyList() }, summarizer, emptyList(), store, now))
        assertNull(store.load())
    }
}
