package com.arturojorge.jarvis.chat

import com.anthropic.models.messages.MessageParam
import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.calendar.CalendarRepository
import com.arturojorge.jarvis.settings.UrgencyRulesStore
import com.arturojorge.jarvis.settings.inMemoryDataStore
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatCacheTest {
    private val zone = ZoneId.of("UTC")
    private val calendar = object : CalendarRepository {
        override suspend fun getEvent(id: String): com.arturojorge.jarvis.calendar.CalendarEvent? = null
        override suspend fun getSeries(id: String): com.arturojorge.jarvis.calendar.SeriesInfo? = null
        override suspend fun changeEvent(p: com.arturojorge.jarvis.chat.EventChangeProposal) = error("no se usa")
        override suspend fun deleteEvent(p: com.arturojorge.jarvis.chat.EventDeleteProposal) = error("no se usa")
        override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime) = emptyList<CalendarEvent>()
        override suspend fun createEvent(p: EventProposal) = error("no se usa")
    }
    private val tools = ChatTools(calendar, UrgencyRulesStore(inMemoryDataStore()), zone)

    @Test fun system_prompt_has_no_clock() = assertFalse(Regex("[0-9]{1,2}:[0-9]{2}").containsMatchIn(SYSTEM_PROMPT))

    @Test fun user_turn_carries_date() {
        val now = ZonedDateTime.parse("2026-12-01T09:30:00-03:00[America/Argentina/Buenos_Aires]")
        assertTrue(userTurnText(now, "hola").startsWith("[Ahora: martes 1 de diciembre de 2026, 09:30"))
        assertTrue(userTurnText(now, "hola").endsWith("\nhola"))
    }

    @Test fun params_cache_last_tool_and_request() {
        val defs = tools.definitions
        assertTrue(defs.size > 1)
        val p = buildChatParams("claude-haiku-5-5", listOf(MessageParam.ofUser("x")), defs)
        val ts = p.tools().get()
        val cached = ts.map { it.tool().get().cacheControl().isPresent }
        assertTrue(cached.last())
        assertTrue(cached.dropLast(1).none { it })
        assertTrue(p.cacheControl().isPresent)
    }
}
