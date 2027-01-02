package app.stillroom

import app.stillroom.domain.*
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class DateFiltersTest {
    private val zone = ZoneId.of("America/Los_Angeles")

    @Test fun savedDatesRoundTripAcrossDaylightSavingChanges() {
        for (day in listOf("2026-03-08", "2026-11-01", "2026-12-20")) {
            for (end in listOf(false, true)) {
                val epoch = requireNotNull(filterDateEpoch(day, end, zone))
                assertEquals(day, filterDateLabel(epoch, end, zone))
            }
        }
        assertEquals("", filterDateLabel(0))
        assertEquals("", filterDateLabel(Long.MAX_VALUE, true))
    }

    @Test fun inclusiveDateUsesNextCalendarDayAcrossDst() {
        val start = requireNotNull(filterDateEpoch("2026-03-08", zone = zone))
        val end = requireNotNull(filterDateEpoch("2026-03-08", true, zone))
        assertEquals(23 * 60 * 60 * 1000L, end - start)
        assertNull(filterDateEpoch("2026-02-30"))
        assertNull(filterDateEpoch("invalid"))
    }

    @Test fun monthAcceptsOnlyValidYearsAndMonths() {
        for (text in listOf("", "2026", "2026-01", "2026-12")) assertTrue(text, validFilterMonth(text))
        for (text in listOf("0000", "202", "abcd", "2026-00", "2026-13", "2026-1")) assertFalse(text, validFilterMonth(text))
    }
}
