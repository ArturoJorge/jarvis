package com.arturojorge.jarvis.calendar

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesTest {
    private val zone = ZoneId.of("America/Argentina/Buenos_Aires")

    @Test fun until_with_time() = assertEquals(LocalDate.of(2026, 6, 29), ruleUntil("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20260630T025959Z", zone))
    @Test fun until_all_day() = assertEquals(LocalDate.of(2026, 6, 30), ruleUntil("RRULE:FREQ=WEEKLY;BYDAY=MO;UNTIL=20260630", zone))
    @Test fun until_missing() = assertNull(ruleUntil("RRULE:FREQ=DAILY;COUNT=5", zone))
    @Test fun weekdays() = assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), ruleWeekdays("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20260630T025959Z"))
    @Test fun ordinal_byday_is_null() = assertNull(ruleWeekdays("RRULE:FREQ=WEEKLY;BYDAY=1MO"))
    @Test fun biweekly_is_null() = assertNull(ruleWeekdays("RRULE:FREQ=WEEKLY;INTERVAL=2;BYDAY=MO"))
    @Test fun interval_one_is_weekly() = assertEquals(setOf(DayOfWeek.MONDAY), ruleWeekdays("RRULE:FREQ=WEEKLY;INTERVAL=1;BYDAY=MO"))
    @Test fun not_weekly() = assertNull(ruleWeekdays("RRULE:FREQ=DAILY;COUNT=5"))
    @Test fun truncate_timed() = assertEquals("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20261201T025959Z", truncatedRule("RRULE:FREQ=WEEKLY;BYDAY=MO,WE;UNTIL=20260630T025959Z", LocalDate.of(2026, 11, 30), false, zone))
    @Test fun truncate_drops_count_and_adds_until() = assertEquals("RRULE:FREQ=WEEKLY;BYDAY=TU;UNTIL=20261130", truncatedRule("RRULE:FREQ=WEEKLY;COUNT=10;BYDAY=TU", LocalDate.of(2026, 11, 30), true, zone))
}
