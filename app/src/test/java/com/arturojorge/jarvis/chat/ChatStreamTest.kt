package com.arturojorge.jarvis.chat

import com.anthropic.models.messages.Message
import com.anthropic.models.messages.MessageDeltaUsage
import com.anthropic.models.messages.Model
import com.anthropic.models.messages.RawContentBlockDeltaEvent
import com.anthropic.models.messages.RawContentBlockStartEvent
import com.anthropic.models.messages.RawContentBlockStopEvent
import com.anthropic.models.messages.RawMessageDeltaEvent
import com.anthropic.models.messages.RawMessageStartEvent
import com.anthropic.models.messages.RawMessageStopEvent
import com.anthropic.models.messages.RawMessageStreamEvent
import com.anthropic.models.messages.StopReason
import com.anthropic.models.messages.TextBlock
import com.anthropic.models.messages.Usage
import com.arturojorge.jarvis.claude.userMessageFor
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatStreamTest {
    private fun textEvents(vararg parts: String): List<RawMessageStreamEvent> {
        val start = Message.builder()
            .id("msg_1").container(null as com.anthropic.models.messages.Container?).diagnostics(null as com.anthropic.models.messages.Diagnostics?).stopDetails(null as com.anthropic.models.messages.RefusalStopDetails?).model(Model.CLAUDE_SONNET_4_5).content(emptyList()).stopReason(null as StopReason?).stopSequence(null as String?)
            .usage(Usage.builder().inputTokens(1).outputTokens(0).cacheCreation(null as com.anthropic.models.messages.CacheCreation?).cacheCreationInputTokens(null as Long?).cacheReadInputTokens(null as Long?).inferenceGeo(null as String?).serverToolUse(null as com.anthropic.models.messages.ServerToolUsage?).serviceTier(null as Usage.ServiceTier?).speed(null as Usage.Speed?).outputTokensDetails(null as com.anthropic.models.messages.OutputTokensDetails?).build())
            .build()
        return buildList {
            add(RawMessageStreamEvent.ofMessageStart(RawMessageStartEvent.builder().message(start).build()))
            add(RawMessageStreamEvent.ofContentBlockStart(
                RawContentBlockStartEvent.builder().index(0).contentBlock(TextBlock.builder().text("").citations(null as List<com.anthropic.models.messages.TextCitation>?).build()).build()))
            parts.forEach { add(RawMessageStreamEvent.ofContentBlockDelta(RawContentBlockDeltaEvent.builder().index(0).textDelta(it).build())) }
            add(RawMessageStreamEvent.ofContentBlockStop(RawContentBlockStopEvent.builder().index(0).build()))
            add(RawMessageStreamEvent.ofMessageDelta(
                RawMessageDeltaEvent.builder()
                    .delta(RawMessageDeltaEvent.Delta.builder().stopReason(StopReason.END_TURN).stopSequence(null as String?).stopDetails(null as com.anthropic.models.messages.RefusalStopDetails?).container(null as com.anthropic.models.messages.Container?).build())
                    .usage(MessageDeltaUsage.builder().outputTokens(2).cacheCreationInputTokens(null as Long?).cacheReadInputTokens(null as Long?).inputTokens(null as Long?).outputTokensDetails(null as com.anthropic.models.messages.OutputTokensDetails?).serverToolUse(null as com.anthropic.models.messages.ServerToolUsage?).build()).build()))
            add(RawMessageStreamEvent.ofMessageStop(RawMessageStopEvent.builder().build()))
        }
    }

    @Test fun deltas_reach_callback_in_order_and_message_is_accumulated() {
        val seen = mutableListOf<String>()
        val m = collectRound(textEvents("Ho", "la"), seen::add)
        assertEquals(listOf("Ho", "la"), seen)
        assertEquals("Hola", m.content().single().text().get().text())
        assertEquals(StopReason.END_TURN, m.stopReason().get())
    }

    @Test fun partial_text_survives_error() {
        val e = IOException("corte")
        val items = itemsOnError(listOf(ChatItem.Assistant("antes")), "Hola", e)
        assertEquals(listOf(ChatItem.Assistant("antes"), ChatItem.Assistant("Hola"), ChatItem.ErrorNote(userMessageFor(e))), items)
    }

    @Test fun blank_partial_is_not_shown_on_error() {
        val e = IOException("corte")
        assertEquals(listOf(ChatItem.ErrorNote(userMessageFor(e))), itemsOnError(emptyList(), "  ", e))
    }
}
