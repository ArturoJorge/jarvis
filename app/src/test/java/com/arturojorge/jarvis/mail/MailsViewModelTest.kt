package com.arturojorge.jarvis.mail

import com.arturojorge.jarvis.settings.SettingsStore
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import com.arturojorge.jarvis.settings.inMemoryDataStore
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MailsViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun empty_inbox_skips_claude() {
        val summarizer = MailSummarizer({ error("no se debe llamar a Claude") }, SettingsStore(inMemoryDataStore()))
        val vm = MailsViewModel({ emptyList() }, summarizer, UrgencyRulesStore(inMemoryDataStore())) { ZonedDateTime.now() }
        vm.onOpen()
        assertEquals(MailsUiState.Empty, vm.state.value)
    }
}
