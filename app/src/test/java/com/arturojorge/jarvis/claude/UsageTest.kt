package com.arturojorge.jarvis.claude

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.arturojorge.jarvis.settings.inMemoryDataStore
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private val dec = YearMonth.of(2026, 12)

class UsageTest {
    @Test fun haiku_cost() =
        assertEquals(0.40, PRICES.getValue("claude-haiku-5-5").cost(Tokens(input = 2_000_000, output = 400_000)), 1e-9)

    @Test fun adds_by_kind() {
        val u = addUsage(addUsage(null, UsageKind.CHAT, "claude-haiku-5-5", Tokens(input = 10), dec), UsageKind.MAILS, "claude-haiku-5-5", Tokens(output = 5), dec)
        assertEquals(10, u.chat.total); assertEquals(5, u.mails.total)
    }

    @Test fun new_month_starts_from_zero() {
        val nov = addUsage(null, UsageKind.CHAT, "claude-haiku-5-5", Tokens(input = 999), YearMonth.of(2026, 11))
        assertEquals(1, addUsage(nov, UsageKind.CHAT, "claude-haiku-5-5", Tokens(input = 1), dec).chat.total)
    }

    @Test fun unknown_model_counts_tokens_without_cost() {
        val u = addUsage(null, UsageKind.CHAT, "mi-modelo", Tokens(input = 1500), dec)
        assertFalse(u.costComplete)
        assertEquals("Este mes: 2 mil tokens" to "Chat: 2 mil · Mails: 0", usageLines(u, dec))
    }

    @Test fun lines_with_cost() {
        val u = MonthUsage("2026-12", chat = Tokens(input = 80_000), mails = Tokens(input = 40_000), costUsd = 0.4)
        assertEquals("Este mes: 120 mil tokens · ≈ US$ 0,40" to "Chat: 80 mil · Mails: 40 mil", usageLines(u, dec))
    }

    @Test fun previous_month_shows_nothing() = assertNull(usageLines(MonthUsage("2026-11", chat = Tokens(input = 5)), dec))

    @Test fun compact() { assertEquals("850", compactTokens(850)); assertEquals("1,2 millones", compactTokens(1_200_000)); assertEquals("1,0 millones", compactTokens(999_999)); assertEquals("999 mil", compactTokens(999_499)) }

    @Test fun corrupt_json_is_no_usage() = runTest {
        val ds = inMemoryDataStore(); ds.edit { it[stringPreferencesKey("month")] = "{roto" }
        assertNull(UsageStore(ds).usage.first())
    }

    @Test fun store_round_trip() = runTest {
        val store = UsageStore(inMemoryDataStore())
        store.record(UsageKind.CHAT, "claude-haiku-5-5", Tokens(input = 1_000_000), dec)
        store.record(UsageKind.MAILS, "claude-haiku-5-5", Tokens(output = 1_000_000), dec)
        val u = store.usage.first()
        assertNotNull(u)
        assertEquals(1_000_000, u!!.chat.total); assertEquals(1_000_000, u.mails.total)
        assertEquals(0.60, u.costUsd, 1e-9)
    }
}

class TokensOfTest {
    // El builder del SDK exige estos campos aunque Jarvis no los use.
    private fun base() = com.anthropic.models.messages.Usage.builder().inputTokens(10L).outputTokens(5L)
        .cacheCreation(null as com.anthropic.models.messages.CacheCreation?)
        .inferenceGeo(null as String?).serverToolUse(null as com.anthropic.models.messages.ServerToolUsage?)
        .serviceTier(null as com.anthropic.models.messages.Usage.ServiceTier?)
        .outputTokensDetails(null as com.anthropic.models.messages.OutputTokensDetails?)
        .speed(null as com.anthropic.models.messages.Usage.Speed?)

    @Test fun without_cache_fields_are_zero() {
        val u = base().cacheReadInputTokens(null as Long?).cacheCreationInputTokens(null as Long?).build()
        assertEquals(Tokens(10, 5, 0, 0), tokensOf(u))
    }

    @Test fun with_cache_fields() {
        val u = base().cacheReadInputTokens(7L).cacheCreationInputTokens(3L).build()
        assertEquals(Tokens(10, 5, 7, 3), tokensOf(u))
    }
}
