package com.arturojorge.jarvis.mail

import com.arturojorge.jarvis.google.GoogleAuth
import com.arturojorge.jarvis.google.call
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

private const val MESSAGES_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages"

class GmailRepository(private val auth: GoogleAuth, private val http: OkHttpClient) {
    /** Ids de la bandeja sin leer desde [since]: un solo pedido barato, para saber qué está leído ahora. */
    suspend fun unreadIds(since: ZonedDateTime): Set<String> {
        val list = MESSAGES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", "in:inbox is:unread after:${since.toEpochSecond()}")
            .addQueryParameter("maxResults", "100")
            .build()
        return Json.parseToJsonElement(auth.call(http, Request.Builder().url(list))).jsonObject["messages"]?.jsonArray
            ?.mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.content }?.toSet() ?: emptySet()
    }

    suspend fun recentInbox(since: ZonedDateTime): List<MailItem> {
        // Gmail lista de más nuevo a más viejo: maxResults=50 es el tope de prepareBatch antes de pedir metadatos.
        val list = MESSAGES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", "in:inbox after:${since.toEpochSecond()}")
            .addQueryParameter("maxResults", "50")
            .build()
        val ids = Json.parseToJsonElement(auth.call(http, Request.Builder().url(list))).jsonObject["messages"]?.jsonArray
            ?.mapNotNull { (it as? JsonObject)?.get("id")?.jsonPrimitive?.content } ?: return emptyList()
        // shortcut: 1 pedido por mail (≤50, secuencial); usar el batch endpoint de Gmail si se vuelve lento
        return prepareBatch(ids.map { id ->
            val url = "$MESSAGES_URL/$id".toHttpUrl().newBuilder()
                .addQueryParameter("format", "metadata")
                .addQueryParameter("metadataHeaders", "From")
                .addQueryParameter("metadataHeaders", "Subject")
                .addQueryParameter("metadataHeaders", "Date")
                .build()
            parseGmailMessage(auth.call(http, Request.Builder().url(url)), since.zone)
        })
    }
}

fun parseGmailMessage(json: String, zone: ZoneId): MailItem {
    val o = Json.parseToJsonElement(json).jsonObject
    fun str(k: String) = o[k]?.jsonPrimitive?.content.orEmpty()
    val headers = o["payload"]?.jsonObject?.get("headers")?.jsonArray.orEmpty()
        .mapNotNull { it as? JsonObject }
        .associate { it["name"]?.jsonPrimitive?.content.orEmpty().lowercase() to it["value"]?.jsonPrimitive?.content.orEmpty() }
    // RFC 2822 sin el comentario final "(ART)"; si no se entiende, internalDate (epoch ms).
    val date = runCatching {
        ZonedDateTime.parse(headers["date"].orEmpty().replace(Regex("""\s*\([^)]*\)\s*$"""), "").trim(), DateTimeFormatter.RFC_1123_DATE_TIME)
            .withZoneSameInstant(zone)
    }.getOrElse { Instant.ofEpochMilli(str("internalDate").toLongOrNull() ?: 0).atZone(zone) }
    val unread = o["labelIds"]?.jsonArray.orEmpty().any { it.jsonPrimitive.content == "UNREAD" }
    return MailItem(str("id"), str("threadId"), headers["from"].orEmpty(), headers["subject"].orEmpty(), date, str("snippet"), unread)
}
