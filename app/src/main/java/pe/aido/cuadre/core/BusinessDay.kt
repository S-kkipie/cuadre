package pe.aido.cuadre.core

import java.time.Instant
import java.time.ZoneId

/** "Today" is the local calendar day; it must roll over at midnight even with the app on screen. */
object BusinessDay {

    private const val MAX_CHECK_MILLIS = 60_000L

    fun startOf(nowMillis: Long, zone: ZoneId): Long =
        Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

    /** How long to wait before checking the day again: until midnight, but at most a minute. */
    fun millisUntilNextCheck(nowMillis: Long, zone: ZoneId): Long {
        val nextDay = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().plusDays(1)
            .atStartOfDay(zone).toInstant().toEpochMilli()
        return (nextDay - nowMillis).coerceIn(1L, MAX_CHECK_MILLIS)
    }
}
