package com.arturojorge.jarvis.notify

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.mail.DailySummary
import com.arturojorge.jarvis.mail.MailItem
import com.arturojorge.jarvis.mail.subjectOrPlaceholder
import com.arturojorge.jarvis.tomorrow.DayWindow
import java.time.LocalTime
import java.time.ZonedDateTime

sealed interface MorningMessage {
    data class Agenda(val events: List<CalendarEvent>) : MorningMessage
    data object Empty : MorningMessage
    data object ReconnectGoogle : MorningMessage
    data object Failed : MorningMessage
}

sealed interface MorningMails {
    data object None : MorningMails
    data object Failed : MorningMails
    /** Pares (remitente, resumen). */
    data class Urgent(val lines: List<Pair<String, String>>) : MorningMails
    /** Pares (remitente, asunto), del más nuevo al más viejo. */
    data class Unread(val lines: List<Pair<String, String>>) : MorningMails
}

fun senderName(from: String): String =
    from.substringBefore('<').trim().trim('"').ifEmpty { from.trim().removeSurrounding("<", ">") }

fun morningMails(daily: DailySummary?): MorningMails {
    if (daily == null) return MorningMails.None
    val byId = daily.mails.associateBy { it.id }
    val lines = daily.summary.mails.filter { it.urgente }.mapNotNull { v -> byId[v.id]?.let { senderName(it.from) to v.resumen } }
    return if (lines.isEmpty()) MorningMails.None else MorningMails.Urgent(lines)
}

fun unreadMorningMails(mails: List<MailItem>): MorningMails =
    mails.filter { it.unread }.sortedByDescending { it.date }
        .map { senderName(it.from) to subjectOrPlaceholder(it.subject) }
        .let { if (it.isEmpty()) MorningMails.None else MorningMails.Unread(it) }

private const val MAX_URGENT_LINES = 3

/** Título y cuerpo del aviso. Los errores de calendario ignoran los mails. */
fun morningContent(msg: MorningMessage, mails: MorningMails): Pair<String, String?> {
    val extra = when (mails) {
        MorningMails.None -> emptyList()
        MorningMails.Failed -> listOf("No pude resumir tus mails")
        is MorningMails.Urgent ->
            mails.lines.take(MAX_URGENT_LINES).map { (from, resumen) -> "Urgente: $from · $resumen" } +
                listOfNotNull(mails.lines.size.minus(MAX_URGENT_LINES).takeIf { it > 0 }?.let { "y $it más" })
        is MorningMails.Unread ->
            mails.lines.take(MAX_URGENT_LINES).map { (from, subject) -> "$from · $subject" } +
                listOfNotNull(mails.lines.size.minus(MAX_URGENT_LINES).takeIf { it > 0 }?.let { "y $it más" })
    }
    val urgentTitle = when (mails) {
        is MorningMails.Urgent -> mails.lines.size.let { " · $it ${if (it == 1) "mail urgente" else "mails urgentes"}" }
        is MorningMails.Unread -> mails.lines.size.let { " · $it ${if (it == 1) "mail sin leer" else "mails sin leer"}" }
        else -> ""
    }
    return when (msg) {
        is MorningMessage.Agenda -> {
            val n = msg.events.size
            val events = msg.events.map { if (it.allDay) "Todo el día · ${it.title}" else "${it.start?.format(hhmm).orEmpty()} ${it.title}" }
            "Hoy: $n ${if (n == 1) "evento" else "eventos"}$urgentTitle" to (events + extra).joinToString("\n")
        }
        MorningMessage.Empty -> "Hoy no tienes eventos$urgentTitle" to extra.joinToString("\n").ifEmpty { null }
        MorningMessage.ReconnectGoogle -> RECONNECT to null
        MorningMessage.Failed -> FAILED to null
    }
}

/** Hoy de [dayStart] a [dayStart] de mañana: el aviso se dispara a dayStart, así que el día es siempre hoy. */
fun todayWindow(now: ZonedDateTime, dayStart: LocalTime): DayWindow {
    val day = now.toLocalDate()
    return DayWindow(day, day.atTime(dayStart).atZone(now.zone), day.plusDays(1).atTime(dayStart).atZone(now.zone))
}

fun morningMessage(result: Result<List<CalendarEvent>>): MorningMessage {
    val events = result.getOrElse {
        return if (it is AuthRequiredException) MorningMessage.ReconnectGoogle else MorningMessage.Failed
    }
    if (events.isEmpty()) return MorningMessage.Empty
    return MorningMessage.Agenda(events.sortedWith(compareBy({ !it.allDay }, { it.start })))
}
