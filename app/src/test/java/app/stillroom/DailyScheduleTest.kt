package app.stillroom

import app.stillroom.domain.nextMorningScan
import java.time.Duration
import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class DailyScheduleTest {
    @Test fun schedulesTodayBeforeSevenAndTomorrowAtOrAfterSeven() {
        assertEquals("2026-12-20T07:00Z", nextMorningScan(ZonedDateTime.parse("2026-12-20T06:59Z")).toString())
        assertEquals("2026-12-21T07:00Z", nextMorningScan(ZonedDateTime.parse("2026-12-20T07:00Z")).toString())
        assertEquals("2027-01-01T07:00Z", nextMorningScan(ZonedDateTime.parse("2026-12-31T23:59Z")).toString())
    }
    @Test fun keepsSevenLocalAcrossDaylightSavingChanges() {
        val spring = ZonedDateTime.parse("2026-03-07T08:00-08:00[America/Los_Angeles]")
        val autumn = ZonedDateTime.parse("2026-10-31T08:00-07:00[America/Los_Angeles]")
        assertEquals(7, nextMorningScan(spring).hour)
        assertEquals(22, Duration.between(spring, nextMorningScan(spring)).toHours())
        assertEquals(7, nextMorningScan(autumn).hour)
        assertEquals(24, Duration.between(autumn, nextMorningScan(autumn)).toHours())
    }
    @Test fun usesThePhonesCurrentTimezone() {
        val now = ZonedDateTime.parse("2026-12-20T06:00+05:00[Asia/Karachi]")
        val next = nextMorningScan(now)
        assertEquals(now.zone, next.zone)
        assertEquals(1, Duration.between(now, next).toHours())
    }
}
