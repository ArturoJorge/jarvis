package com.arturojorge.jarvis.calendar

import com.arturojorge.jarvis.chat.EventProposal
import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.google.AuthResult
import com.arturojorge.jarvis.google.GoogleAuth
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

interface CalendarRepository {
    suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime): List<CalendarEvent>
    suspend fun createEvent(p: EventProposal)
}

private const val EVENTS_URL = "https://www.googleapis.com/calendar/v3/calendars/primary/events"

class GoogleCalendarRepository(
    private val auth: GoogleAuth,
    private val http: OkHttpClient,
) : CalendarRepository {
    override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime): List<CalendarEvent> {
        val url = EVENTS_URL.toHttpUrl().newBuilder()
            .addQueryParameter("timeMin", from.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
            .addQueryParameter("timeMax", to.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
            .addQueryParameter("singleEvents", "true")
            .addQueryParameter("orderBy", "startTime")
            .build()
        // shortcut: ignores nextPageToken (250 events/page), fine for day/week windows; paginate if ranges grow
        return parseEvents(execute(Request.Builder().url(url)), from.zone)
    }

    override suspend fun createEvent(p: EventProposal) {
        val zone = ZoneId.systemDefault()
        val body = buildJsonObject {
            put("summary", p.title)
            p.description?.let { put("description", it) }
            if (p.allDay) {
                putJsonObject("start") { put("date", p.date.toString()) }
                putJsonObject("end") { put("date", p.date.plusDays(1).toString()) }
            } else {
                fun at(t: java.time.LocalTime?) = p.date.atTime(t).atZone(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                putJsonObject("start") { put("dateTime", at(p.start)); put("timeZone", zone.id) }
                putJsonObject("end") { put("dateTime", at(p.end)); put("timeZone", zone.id) }
            }
        }.toString()
        val req = Request.Builder().url(EVENTS_URL).post(body.toRequestBody("application/json".toMediaType()))
        // No se lee el cuerpo: tras un 2xx el evento existe y nada debe fallar (evita duplicados al reintentar).
        execute(req, readBody = false)
    }

    private suspend fun execute(req: Request.Builder, readBody: Boolean = true): String {
        val token = when (val r = auth.token()) {
            is AuthResult.Token -> r.value
            is AuthResult.NeedsConsent -> throw AuthRequiredException(r.intent)
            is AuthResult.Failed -> throw IOException("Google auth failed", r.cause)
        }
        return withContext(Dispatchers.IO) {
            http.newCall(req.header("Authorization", "Bearer $token").build()).execute().use { resp ->
                if (resp.code == 401) throw AuthRequiredException(null)
                if (!resp.isSuccessful) throw IOException("Calendar HTTP ${resp.code}")
                if (readBody) resp.body.string() else ""
            }
        }
    }
}
