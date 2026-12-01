package com.arturojorge.jarvis.mail

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class GmailJsonTest {
    private val zone = ZoneId.of("UTC")
    private fun msg(date: String) = """{"id":"m1","threadId":"t1","snippet":"hola","internalDate":"1796025600000",
        "payload":{"headers":[{"name":"From","value":"Ana <ana@x.com>"},{"name":"Subject","value":"Parcial"},{"name":"Date","value":"$date"}]}}"""

    @Test fun parses_rfc2822_date_with_comment() {
        val m = parseGmailMessage(msg("Mon, 30 Nov 2026 10:15:00 -0300 (ART)"), zone)
        assertEquals(MailItem("m1", "t1", "Ana <ana@x.com>", "Parcial", m.date, "hola"), m)
        assertEquals(13, m.date.hour)
    }

    @Test fun bad_date_falls_back_to_internalDate() {
        assertEquals(1796025600000, parseGmailMessage(msg("ayer"), zone).date.toInstant().toEpochMilli())
    }

    @Test fun unread_label_is_read() {
        val json = msg("Mon, 30 Nov 2026 10:15:00 -0300").replace("\"snippet\"", "\"labelIds\":[\"INBOX\",\"UNREAD\"],\"snippet\"")
        assertEquals(true, parseGmailMessage(json, zone).unread)
        assertEquals(false, parseGmailMessage(msg("Mon, 30 Nov 2026 10:15:00 -0300"), zone).unread)
    }
}
