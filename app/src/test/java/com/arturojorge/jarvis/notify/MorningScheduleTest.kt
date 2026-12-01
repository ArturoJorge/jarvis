package com.arturojorge.jarvis.notify

import com.arturojorge.jarvis.calendar.CalendarEvent
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.mail.DailySummary
import com.arturojorge.jarvis.mail.MailItem
import com.arturojorge.jarvis.mail.MailSummary
import com.arturojorge.jarvis.mail.MailVerdict
import com.arturojorge.jarvis.mail.SavedMail
import java.io.IOException
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MorningScheduleTest {
    private val z = ZoneOffset.ofHours(-3)

    @Test fun today_window_from_day_start() {
        val w = todayWindow(ZonedDateTime.of(2026, 12, 3, 6, 0, 0, 0, z), LocalTime.of(6, 0))
        assertEquals(ZonedDateTime.of(2026, 12, 3, 6, 0, 0, 0, z), w.from)
        assertEquals(ZonedDateTime.of(2026, 12, 4, 6, 0, 0, 0, z), w.to)
    }

    private fun ev(id: String, allDay: Boolean, h: Int?) = ZonedDateTime.of(2026, 12, 3, h ?: 0, 0, 0, 0, z).let {
        CalendarEvent(id, id, allDay, it.toLocalDate(), if (allDay) null else it, if (allDay) null else it.plusHours(1))
    }

    @Test fun morning_sorts_all_day_first_then_time() {
        val m = morningMessage(Result.success(listOf(ev("b", false, 10), ev("a", false, 8), ev("d", true, null))))
        assertEquals(listOf("d", "a", "b"), (m as MorningMessage.Agenda).events.map { it.id })
    }

    private val agenda1 = MorningMessage.Agenda(listOf(ev("a", false, 9)))
    private fun verdict(id: String, urgente: Boolean = false) = MailVerdict(id, "r$id", urgente, "m")
    private fun saved(id: String) = SavedMail(id, "t$id", "\"S$id\" <$id@x.com>", "s")
    private fun dailyWith(vararg v: MailVerdict, mails: List<SavedMail>) =
        DailySummary(MailSummary("g", v.toList()), mails, "2026-12-03T06:00:00-03:00")

    @Test fun agenda_with_two_urgent() {
        val (t, b) = morningContent(MorningMessage.Agenda(listOf(ev("a", false, 9))), MorningMails.Urgent(listOf("Facultad" to "Entrega del TP", "Banco" to "Movimiento")))
        assertEquals("Hoy: 1 evento · 2 mails urgentes", t)
        assertEquals("09:00 a\nUrgente: Facultad · Entrega del TP\nUrgente: Banco · Movimiento", b)
    }
    @Test fun one_urgent_is_singular() =
        assertEquals("Hoy: 1 evento · 1 mail urgente", morningContent(agenda1, MorningMails.Urgent(listOf("X" to "y"))).first)
    @Test fun more_than_three_adds_count() {
        val b = morningContent(agenda1, MorningMails.Urgent((1..4).map { "R$it" to "r$it" })).second!!
        assertTrue(b.endsWith("Urgente: R3 · r3\ny 1 más"))
    }
    @Test fun exactly_three_has_no_count() =
        assertFalse(morningContent(agenda1, MorningMails.Urgent((1..3).map { "R$it" to "r$it" })).second!!.contains("más"))
    @Test fun failed_adds_line_and_keeps_agenda() =
        assertEquals("09:00 a\nNo pude resumir tus mails", morningContent(agenda1, MorningMails.Failed).second)
    @Test fun empty_day_with_urgent() =
        assertEquals("Hoy no tienes eventos · 1 mail urgente", morningContent(MorningMessage.Empty, MorningMails.Urgent(listOf("X" to "y"))).first)
    @Test fun empty_day_with_failed() =
        assertEquals("Hoy no tienes eventos" to "No pude resumir tus mails", morningContent(MorningMessage.Empty, MorningMails.Failed))
    @Test fun none_keeps_v1_text() = assertEquals("Hoy: 1 evento" to "09:00 a", morningContent(agenda1, MorningMails.None))
    @Test fun calendar_errors_ignore_mails() =
        assertEquals("Reconecta Google para ver tu agenda" to null, morningContent(MorningMessage.ReconnectGoogle, MorningMails.Failed))
    @Test fun unknown_ids_are_ignored() =
        assertEquals(MorningMails.None, morningMails(dailyWith(verdict("zz", urgente = true), mails = listOf(saved("a")))))
    @Test fun urgent_lines_use_sender_and_summary() =
        assertEquals(MorningMails.Urgent(listOf("Sa" to "ra")), morningMails(dailyWith(verdict("a", true), verdict("b"), mails = listOf(saved("a"), saved("b")))))
    @Test fun null_daily_is_none() = assertEquals(MorningMails.None, morningMails(null))
    @Test fun sender_name_cleanup() {
        assertEquals("Banco X", senderName("\"Banco X\" <n@b.com>"))
        assertEquals("a@b.com", senderName("a@b.com"))
        assertEquals("a@b.com", senderName("<a@b.com>"))
    }

    @Test fun morning_empty_when_no_events() = assertEquals(MorningMessage.Empty, morningMessage(Result.success(emptyList())))
    @Test fun morning_auth_failure_gives_reconnect() =
        assertEquals(MorningMessage.ReconnectGoogle, morningMessage(Result.failure(AuthRequiredException(null))))
    @Test fun morning_io_failure_gives_failed() = assertEquals(MorningMessage.Failed, morningMessage(Result.failure(IOException("x"))))

    private fun mail(from: String, subject: String, unread: Boolean, hour: Int = 8) =
        MailItem("$from$subject", "t", from, subject, ZonedDateTime.of(2026, 12, 3, hour, 0, 0, 0, z), "", unread)

    @Test fun unread_lines_use_sender_and_subject() =
        assertEquals(MorningMails.Unread(listOf("Ana" to "(sin asunto)")), unreadMorningMails(listOf(mail("Ana <a@x>", "", unread = true), mail("b@x", "Leído", unread = false))))

    @Test fun unread_lines_are_newest_first() =
        assertEquals(MorningMails.Unread(listOf("N" to "n", "V" to "v")), unreadMorningMails(listOf(mail("V", "v", true, 7), mail("N", "n", true, 9))))

    @Test fun no_unread_is_none() = assertEquals(MorningMails.None, unreadMorningMails(listOf(mail("b@x", "x", unread = false))))

    @Test fun unread_content() {
        val (title, body) = morningContent(MorningMessage.Empty, MorningMails.Unread((1..5).map { "R$it" to "A$it" }))
        assertEquals("Hoy no tienes eventos · 5 mails sin leer", title)
        assertEquals("R1 · A1\nR2 · A2\nR3 · A3\ny 2 más", body)
    }

    @Test fun one_unread_title_is_singular() =
        assertTrue(morningContent(agenda1, MorningMails.Unread(listOf("X" to "y"))).first.endsWith("· 1 mail sin leer"))
}
