package com.arturojorge.jarvis.calendar

import java.time.LocalDate
import java.time.ZonedDateTime

data class CalendarEvent(
    val id: String,
    val title: String,
    val allDay: Boolean,
    val date: LocalDate,
    val start: ZonedDateTime?,
    val end: ZonedDateTime?,
    val seriesId: String? = null,
)
