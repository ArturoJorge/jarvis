package com.arturojorge.jarvis.calendar

import com.arturojorge.jarvis.chat.EventChangeProposal
import com.arturojorge.jarvis.chat.EventDeleteProposal
import com.arturojorge.jarvis.chat.EventProposal
import com.arturojorge.jarvis.google.GoogleAuth
import com.arturojorge.jarvis.google.GoogleHttpException
import com.arturojorge.jarvis.google.call
import java.time.LocalDate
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
    suspend fun changeEvent(p: EventChangeProposal)
    suspend fun deleteEvent(p: EventDeleteProposal)
}

private const val EVENTS_URL = "https://www.googleapis.com/calendar/v3/calendars/primary/events"
private val JSON = "application/json".toMediaType()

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
        val req = Request.Builder().url(EVENTS_URL).post(body.toRequestBody(JSON))
        // No se lee el cuerpo: tras un 2xx el evento existe y nada debe fallar (evita duplicados al reintentar).
        auth.call(http, req, readBody = false)
    }

    override suspend fun getEvent(id: String): CalendarEvent? = fetch(id)?.let { parseEvent(it, ZoneId.systemDefault()) }

    override suspend fun getSeries(id: String): SeriesInfo? = fetch(id)?.let { parseSeries(it, ZoneId.systemDefault()) }

    override suspend fun changeEvent(p: EventChangeProposal) = ZoneId.systemDefault().let { applyChange(api, p, LocalDate.now(it), it) }

    override suspend fun deleteEvent(p: EventDeleteProposal) = ZoneId.systemDefault().let { applyDelete(api, p, LocalDate.now(it), it) }

    private val api = object : EventsApi {
        override suspend fun series(id: String) = getSeries(id)
        override suspend fun patch(id: String, body: String) {
            auth.call(http, Request.Builder().url(eventUrl(id)).patch(body.toRequestBody(JSON)), readBody = false)
        }
        override suspend fun delete(id: String) {
            auth.call(http, Request.Builder().url(eventUrl(id)).delete(), readBody = false)
        }
        override suspend fun create(body: String) {
            auth.call(http, Request.Builder().url(EVENTS_URL).post(body.toRequestBody(JSON)), readBody = false)
        }
    }

    private fun eventUrl(id: String) = EVENTS_URL.toHttpUrl().newBuilder().addPathSegment(id).build()

    private suspend fun fetch(id: String): String? {
        return try {
            auth.call(http, Request.Builder().url(eventUrl(id)))
        } catch (e: GoogleHttpException) {
            if (e.code == 404 || e.code == 410) null else throw e
        }
    }
}
