package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.aido.cuadre.core.AnnounceQuota
import pe.aido.cuadre.core.AnnounceQuota.Counter
import java.time.LocalDate

class AnnounceQuotaTest {
    private val monday = LocalDate.of(2026, 12, 21)
    private val tuesday = LocalDate.of(2026, 12, 22)

    @Test fun freeMayAnnounceBelowTen() = assertTrue(AnnounceQuota.mayAnnounce(false, 9))
    @Test fun freeMayNotAnnounceAtTen() = assertFalse(AnnounceQuota.mayAnnounce(false, 10))
    @Test fun proAlwaysMayAnnounce() = assertTrue(AnnounceQuota.mayAnnounce(true, 500))

    @Test fun counterCountsWithinTheSameDay() {
        val c = Counter(monday.toString(), 3)
        assertEquals(3, c.on(monday))
        assertEquals(Counter(monday.toString(), 4), c.counted(monday))
    }

    @Test fun counterResetsWhenTheDayChanges() {
        val c = Counter(monday.toString(), 10)
        assertEquals(0, c.on(tuesday))
        assertEquals(Counter(tuesday.toString(), 1), c.counted(tuesday))
    }

    @Test fun emptyCounterStartsAtZero() = assertEquals(0, Counter(null, 0).on(monday))
}
