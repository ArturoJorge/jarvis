package com.arturojorge.jarvis.calendar

import com.arturojorge.jarvis.google.AuthRequiredException
import com.arturojorge.jarvis.google.AuthResult
import com.arturojorge.jarvis.google.GoogleAuth
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

interface CalendarRepository {
    suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime): List<CalendarEvent>
}

class GoogleCalendarRepository(
    private val auth: GoogleAuth,
    private val http: OkHttpClient,
) : CalendarRepository {
    override suspend fun listEvents(from: ZonedDateTime, to: ZonedDateTime): List<CalendarEvent> {
        val token = when (val r = auth.token()) {
            is AuthResult.Token -> r.value
            is AuthResult.NeedsConsent -> throw AuthRequiredException(r.intent)
            is AuthResult.Failed -> throw IOException("Google auth failed", r.cause)
        }
        val url = "https://www.googleapis.com/calendar/v3/calendars/primary/events".toHttpUrl().newBuilder()
            .addQueryParameter("timeMin", from.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
            .addQueryParameter("timeMax", to.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
            .addQueryParameter("singleEvents", "true")
            .addQueryParameter("orderBy", "startTime")
            .build()
        // shortcut: ignores nextPageToken (250 events/page), fine for day/week windows; paginate if ranges grow
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        return withContext(Dispatchers.IO) {
            http.newCall(req).execute().use { resp ->
                if (resp.code == 401) throw AuthRequiredException(null)
                if (!resp.isSuccessful) throw IOException("Calendar HTTP ${resp.code}")
                parseEvents(resp.body.string(), from.zone)
            }
        }
    }
}
