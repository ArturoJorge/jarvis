package com.arturojorge.jarvis.mail

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class MailSectionsTest {
    private val zone = ZoneId.of("America/Argentina/Buenos_Aires")
    private val now = ZonedDateTime.of(2026, 12, 1, 18, 0, 0, 0, zone)

    private fun mail(id: String, hoursAgo: Long, unread: Boolean) =
        SavedMail(id, "t$id", "R$id", "S$id", now.minusHours(hoursAgo).toString(), unread)
    private fun v(id: String, urgente: Boolean) = MailVerdict(id, "resumen $id", urgente, if (urgente) "motivo" else "")

    private val daily = DailySummary(
        MailSummary("general", listOf(v("a", true), v("b", false), v("c", true), v("zz", true))),
        listOf(mail("a", 1, unread = true), mail("b", 2, unread = true), mail("c", 3, unread = false), mail("d", 4, unread = false)),
        now.toString(),
    )

    @Test fun splits_by_saved_unread_state() {
        val s = mailSections(daily, null)
        assertEquals(listOf("a"), s.urgentUnread.map { it.mail.id })
        assertEquals(listOf("b"), s.otherUnread.map { it.mail.id })
        // Leídos: el urgente "c" ya leído no lleva tarjeta; "d" no tiene veredicto (sin clasificar). Id inventado "zz" se ignora.
        assertEquals(listOf("c", "d"), s.read.map { it.mail.id })
        assertEquals(null, s.read[1].verdict)
    }

    @Test fun current_gmail_state_wins_over_saved() {
        val s = mailSections(daily, unreadNow = setOf("c"))
        assertEquals(listOf("c"), s.urgentUnread.map { it.mail.id })
        assertEquals(emptyList<String>(), s.otherUnread.map { it.mail.id })
        assertEquals(listOf("a", "b", "d"), s.read.map { it.mail.id })
    }

    @Test fun newest_first_and_missing_date_last() {
        val old = DailySummary(MailSummary("g", emptyList()), listOf(SavedMail("x", "t", "R", "S"), mail("y", 5, true), mail("z", 1, true)), now.toString())
        assertEquals(listOf("z", "y", "x"), mailSections(old, null).otherUnread.map { it.mail.id })
    }

    @Test fun time_labels() {
        assertEquals("10:42", mailTime(now.withHour(10).withMinute(42), now))
        assertEquals("ayer", mailTime(now.minusDays(1), now))
        assertEquals("dom 29/11", mailTime(now.minusDays(2), now))
    }
}
