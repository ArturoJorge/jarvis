package com.arturojorge.jarvis.calendar

import com.arturojorge.jarvis.chat.EventProposal
import com.arturojorge.jarvis.google.GoogleAuth
import com.arturojorge.jarvis.google.GoogleHttpException
import com.arturojorge.jarvis.google.call
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

interface CalendarRepository {
    suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime): List<CalendarEvent>
    suspend fun createEvent(p: EventProposal)
    /** `null` si el evento no existe (404/410). */
    suspend fun getEvent(id: String): CalendarEvent?
    suspend fun getSeries(id: String): SeriesInfo?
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
        return parseEvents(auth.call(http, Request.Builder().url(url)), from.zone)
    }

    override suspend fun createEvent(p: EventProposal) {
        val body = eventRequestBody(p, ZoneId.systemDefault())
        val req = Request.Builder().url(EVENTS_URL).post(body.toRequestBody("application/json".toMediaType()))
        // No se lee el cuerpo: tras un 2xx el evento existe y nada debe fallar (evita duplicados al reintentar).
        auth.call(http, req, readBody = false)
    }

    override suspend fun getEvent(id: String): CalendarEvent? = fetch(id)?.let { parseEvent(it, ZoneId.systemDefault()) }

    override suspend fun getSeries(id: String): SeriesInfo? = fetch(id)?.let { parseSeries(it, ZoneId.systemDefault()) }

    private suspend fun fetch(id: String): String? {
        val url = EVENTS_URL.toHttpUrl().newBuilder().addPathSegment(id).build()
        return try {
            auth.call(http, Request.Builder().url(url))
        } catch (e: GoogleHttpException) {
            if (e.code == 404 || e.code == 410) null else throw e
        }
    }
}
