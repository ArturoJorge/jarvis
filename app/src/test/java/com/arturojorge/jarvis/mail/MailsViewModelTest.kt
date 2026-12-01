package com.arturojorge.jarvis.mail

import com.arturojorge.jarvis.settings.SettingsStore
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import com.arturojorge.jarvis.settings.inMemoryDataStore
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MailsViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val noClaude = MailSummarizer({ error("no se debe llamar a Claude") }, SettingsStore(inMemoryDataStore()))
    private val rules = UrgencyRulesStore(inMemoryDataStore())
    private val store = DailySummaryStore(inMemoryDataStore())
    private val today10am = ZonedDateTime.now().withHour(10).withMinute(0)

    private fun dailyAt(at: ZonedDateTime) =
        DailySummary(MailSummary("resumen", emptyList()), listOf(SavedMail("1", "t1", "ana", "hola")), at.toString())

    private fun item(id: String, unread: Boolean = false) =
        MailItem(id, "t$id", "ana", "asunto $id", today10am.minusHours(1), "snippet", unread)

    @Test fun off_lists_mails_without_claude_and_without_saving() {
        val vm = MailsViewModel({ listOf(item("1", unread = true)) }, noClaude, rules, store, useClaude = { false }) { ZonedDateTime.now() }
        vm.onOpen()
        val s = vm.state.value as MailsUiState.Ready
        assertFalse(s.specialized)
        assertEquals(setOf("1"), s.unread)
        assertNull(runBlocking { store.load() })
    }

    @Test fun useClaude_throwing_falls_back_to_simple_list() {
        val vm = MailsViewModel({ listOf(item("1")) }, noClaude, rules, store, useClaude = { throw java.io.IOException("keystore") }) { today10am }
        vm.onOpen()
        assertFalse((vm.state.value as MailsUiState.Ready).specialized)
        vm.refresh()
        assertFalse((vm.state.value as MailsUiState.Ready).specialized)
    }

    @Test fun off_ignores_saved_summary_and_on_uses_it_again() {
        val daily = dailyAt(today10am.withHour(6)); runBlocking { store.save(daily) }
        val off = MailsViewModel({ listOf(item("9")) }, noClaude, rules, store, useClaude = { false }) { today10am }
        off.onOpen()
        assertEquals(listOf("9"), (off.state.value as MailsUiState.Ready).daily.mails.map { it.id })
        val on = MailsViewModel({ error("no") }, noClaude, rules, store, useClaude = { true }) { today10am }
        on.onOpen()
        assertEquals(daily, (on.state.value as MailsUiState.Ready).daily)
    }

    @Test fun off_with_empty_inbox_is_empty() {
        val vm = MailsViewModel({ emptyList() }, noClaude, rules, store, useClaude = { false }) { today10am }
        vm.onOpen()
        assertEquals(MailsUiState.Empty, vm.state.value)
    }

    @Test fun off_refresh_refetches_without_claude() {
        var mails = listOf(item("1"))
        val vm = MailsViewModel({ mails }, noClaude, rules, store, useClaude = { false }) { today10am }
        vm.onOpen()
        mails = listOf(item("2", unread = true), item("1"))
        vm.refresh()
        val s = vm.state.value as MailsUiState.Ready
        assertFalse(s.specialized)
        assertEquals(setOf("1", "2"), s.daily.mails.map { it.id }.toSet())
        assertEquals(setOf("2"), s.unread)
    }

    @Test fun empty_inbox_skips_claude() {
        val vm = MailsViewModel({ emptyList() }, noClaude, rules, store) { ZonedDateTime.now() }
        vm.onOpen()
        assertEquals(MailsUiState.Empty, vm.state.value)
    }

    @Test fun saved_today_is_shown_without_fetching() {
        val daily = dailyAt(today10am.withHour(6))
        runBlocking { store.save(daily) }
        val vm = MailsViewModel({ error("no se debe pedir a Gmail") }, noClaude, rules, store) { today10am }
        vm.onOpen()
        assertEquals(MailsUiState.Ready(daily), vm.state.value)
    }

    @Test fun saved_yesterday_is_regenerated() {
        runBlocking { store.save(dailyAt(today10am.minusDays(1).withHour(6))) }
        var fetched = false
        val vm = MailsViewModel({ fetched = true; emptyList() }, noClaude, rules, store) { today10am }
        vm.onOpen()
        assertTrue(fetched)
    }

    @Test fun saved_today_in_other_zone_counts_as_today() {
        val daily = dailyAt(ZonedDateTime.parse("2026-12-01T03:00:00Z"))
        runBlocking { store.save(daily) }
        val now = ZonedDateTime.parse("2026-11-30T23:00:00-05:00")
        val vm = MailsViewModel({ error("no se debe pedir a Gmail") }, noClaude, rules, store) { now }
        vm.onOpen()
        assertEquals(MailsUiState.Ready(daily), vm.state.value)
    }

    @Test fun unread_state_is_fetched_from_gmail_on_open() {
        val daily = dailyAt(today10am.withHour(6))
        runBlocking { store.save(daily) }
        val vm = MailsViewModel({ error("no se debe pedir la bandeja") }, noClaude, rules, store, unreadIds = { setOf("1") }) { today10am }
        vm.onOpen()
        assertEquals(MailsUiState.Ready(daily, setOf("1")), vm.state.value)
    }

    @Test fun unread_fetch_failure_keeps_saved_state() {
        val daily = dailyAt(today10am.withHour(6))
        runBlocking { store.save(daily) }
        val vm = MailsViewModel({ error("no") }, noClaude, rules, store, unreadIds = { throw java.io.IOException() }) { today10am }
        vm.onOpen()
        assertEquals(MailsUiState.Ready(daily, null), vm.state.value)
    }
}
