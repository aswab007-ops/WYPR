package app.stillroom.domain

import java.time.ZonedDateTime

fun nextMorningScan(now: ZonedDateTime): ZonedDateTime {
    val today = now.toLocalDate().atTime(7, 0).atZone(now.zone)
    return if (today.isAfter(now)) today else today.plusDays(1)
}
