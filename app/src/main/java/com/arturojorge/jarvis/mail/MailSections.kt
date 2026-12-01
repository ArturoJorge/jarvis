package com.arturojorge.jarvis.mail

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MailEntry(val mail: SavedMail, val verdict: MailVerdict?) {
    val date: ZonedDateTime? get() = mail.date?.let { runCatching { ZonedDateTime.parse(it) }.getOrNull() }
}

/** Sin leer primero (los urgentes en tarjeta) y los leídos abajo; cada grupo del más nuevo al más viejo. */
data class MailSections(val urgentUnread: List<MailEntry>, val otherUnread: List<MailEntry>, val read: List<MailEntry>)

/** [unreadNow] es lo que Gmail dice ahora; si no se pudo consultar (null) se usa lo guardado con el resumen. */
fun mailSections(daily: DailySummary, unreadNow: Set<String>?): MailSections {
    // Solo veredictos de ids que mandamos: si Claude inventa uno, se ignora.
    val verdicts = daily.summary.mails.associateBy { it.id }
    val entries = daily.mails.map { MailEntry(it, verdicts[it.id]) }
        .sortedWith(compareByDescending<MailEntry, ZonedDateTime?>(nullsFirst()) { it.date })
    val (unread, read) = entries.partition { unreadNow?.contains(it.mail.id) ?: it.mail.unread }
    val (urgent, other) = unread.partition { it.verdict?.urgente == true }
    return MailSections(urgent, other, read)
}

fun subjectOrPlaceholder(subject: String): String = subject.ifBlank { "(sin asunto)" }

private val es = Locale.forLanguageTag("es")
private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
private val shortDay = DateTimeFormatter.ofPattern("EEE d/M", es)

/** "10:42" si es de hoy, "ayer", o "dom 29/11". */
fun mailTime(date: ZonedDateTime, now: ZonedDateTime): String {
    val d = date.withZoneSameInstant(now.zone).toLocalDate()
    return when (d) {
        now.toLocalDate() -> date.withZoneSameInstant(now.zone).format(hhmm)
        now.toLocalDate().minusDays(1) -> "ayer"
        else -> date.withZoneSameInstant(now.zone).format(shortDay)
    }
}
