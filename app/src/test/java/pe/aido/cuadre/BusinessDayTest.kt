package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Test
import pe.aido.cuadre.core.BusinessDay
import java.time.ZoneId
import java.time.ZonedDateTime

class BusinessDayTest {

    private val lima = ZoneId.of("America/Lima")
    private fun at(d: Int, h: Int, m: Int, s: Int) =
        ZonedDateTime.of(2026, 12, d, h, m, s, 0, lima).toInstant().toEpochMilli()

    @Test fun startOfDayIsLocalMidnight() {
        assertEquals(at(21, 0, 0, 0), BusinessDay.startOf(at(21, 23, 59, 50), lima))
    }

    @Test fun tenSecondsBeforeMidnightTheNextCheckIsAtMidnight() {
        assertEquals(10_000L, BusinessDay.millisUntilNextCheck(at(21, 23, 59, 50), lima))
    }

    // A clock change (manual time, time zone) moves midnight; never sleep long on a stale guess.
    @Test fun farFromMidnightChecksAgainWithinAMinute() {
        assertEquals(60_000L, BusinessDay.millisUntilNextCheck(at(21, 12, 0, 0), lima))
    }

    @Test fun justAfterMidnightTodayIsTheNewDay() {
        assertEquals(at(22, 0, 0, 0), BusinessDay.startOf(at(22, 0, 0, 10), lima))
    }
}
