package com.arturojorge.jarvis.claude

import java.time.YearMonth
import java.util.Locale
import kotlinx.serialization.Serializable

enum class UsageKind { CHAT, MAILS }

fun interface UsageRecorder { suspend fun record(kind: UsageKind, model: String, t: Tokens) }

fun tokensOf(u: com.anthropic.models.messages.Usage) = Tokens(
    u.inputTokens(),
    u.outputTokens(),
    u.cacheReadInputTokens().orElse(0L),
    u.cacheCreationInputTokens().orElse(0L),
)

@Serializable
data class Tokens(val input: Long = 0, val output: Long = 0, val cacheRead: Long = 0, val cacheWrite: Long = 0) {
    val total: Long get() = input + output + cacheRead + cacheWrite
    operator fun plus(o: Tokens) = Tokens(input + o.input, output + o.output, cacheRead + o.cacheRead, cacheWrite + o.cacheWrite)
}

/** USD por millón de tokens. */
data class ModelPrice(val input: Double, val output: Double, val cacheRead: Double, val cacheWrite: Double)

// shortcut: precio de prompts ≤100K, los de Jarvis son mucho menores; revisar si eso cambia
val PRICES: Map<String, ModelPrice> = mapOf(
    "claude-haiku-5-5" to ModelPrice(0.10, 0.50, 0.01, 0.125),
    "claude-sonnet-5-5" to ModelPrice(2.00, 10.00, 0.10, 2.50),
    "claude-opus-5-5" to ModelPrice(4.00, 20.00, 0.20, 5.00),
    "claude-fable-5-2" to ModelPrice(8.00, 40.00, 0.20, 10.00),
)

fun ModelPrice.cost(t: Tokens): Double =
    (t.input * input + t.output * output + t.cacheRead * cacheRead + t.cacheWrite * cacheWrite) / 1_000_000.0

@Serializable
data class MonthUsage(
    val month: String,
    val chat: Tokens = Tokens(),
    val mails: Tokens = Tokens(),
    val costUsd: Double = 0.0,
    val costComplete: Boolean = true,
)

fun addUsage(current: MonthUsage?, kind: UsageKind, model: String, t: Tokens, month: YearMonth): MonthUsage {
    val base = current?.takeIf { it.month == month.toString() } ?: MonthUsage(month.toString())
    val price = PRICES[model]
    return base.copy(
        chat = if (kind == UsageKind.CHAT) base.chat + t else base.chat,
        mails = if (kind == UsageKind.MAILS) base.mails + t else base.mails,
        costUsd = base.costUsd + (price?.cost(t) ?: 0.0),
        costComplete = base.costComplete && price != null,
    )
}

fun usageLines(u: MonthUsage?, month: YearMonth): Pair<String, String>? {
    if (u == null || u.month != month.toString()) return null
    val cost = if (u.costComplete) " · ≈ US$ " + String.format(Locale("es"), "%.2f", u.costUsd) else ""
    return "Este mes: ${compactTokens(u.chat.total + u.mails.total)} tokens$cost" to
        "Chat: ${compactTokens(u.chat.total)} · Mails: ${compactTokens(u.mails.total)}"
}

fun compactTokens(n: Long): String = when {
    n < 1_000 -> n.toString()
    n < 1_000_000 -> "${Math.round(n / 1000.0)} mil"
    else -> String.format(Locale("es"), "%.1f", n / 1_000_000.0) + " millones"
}
