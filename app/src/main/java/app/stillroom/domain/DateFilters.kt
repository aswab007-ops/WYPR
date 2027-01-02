package app.stillroom.domain

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

fun filterDateEpoch(text: String, exclusiveEnd: Boolean = false, zone: ZoneId = ZoneId.systemDefault()): Long? =
    runCatching {
        LocalDate.parse(text.trim()).plusDays(if (exclusiveEnd) 1 else 0)
            .atStartOfDay(zone).toInstant().toEpochMilli()
    }.getOrNull()

fun filterDateLabel(millis: Long, exclusiveEnd: Boolean = false, zone: ZoneId = ZoneId.systemDefault()): String {
    if (millis == 0L || millis == Long.MAX_VALUE) return ""
    return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        .minusDays(if (exclusiveEnd) 1 else 0).toString()
}

fun validFilterMonth(text: String): Boolean = text.isBlank() ||
    (text.matches(Regex("[0-9]{4}")) && text.toInt() in 1..9999) ||
    (text.matches(Regex("[0-9]{4}-[0-9]{2}")) &&
        runCatching { YearMonth.parse(text).year in 1..9999 }.getOrDefault(false))
