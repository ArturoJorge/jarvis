package com.arturojorge.jarvis.mail

import java.time.ZonedDateTime

data class MailItem(
    val id: String,
    val threadId: String,
    val from: String,
    val subject: String,
    val date: ZonedDateTime,
    val snippet: String,
    val unread: Boolean = false,
)

fun prepareBatch(mails: List<MailItem>, max: Int = 50): List<MailItem> = mails.sortedByDescending { it.date }.take(max)
