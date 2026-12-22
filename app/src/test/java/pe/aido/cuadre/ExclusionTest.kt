package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.aido.cuadre.core.DailyHistory
import pe.aido.cuadre.core.Exclusion
import pe.aido.cuadre.core.ExclusionReason
import pe.aido.cuadre.core.IncomeCsv
import pe.aido.cuadre.core.VerificationEngine
import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import pe.aido.cuadre.domain.PaymentDirection
import pe.aido.cuadre.domain.PaymentEvent
import pe.aido.cuadre.domain.Wallet
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ExclusionTest {

    private val lima = ZoneId.of("America/Lima")

    private fun paid(amount: Double, at: String, excluded: Exclusion? = null) = ConfirmedPayment(
        id = "$amount@$at",
        event = PaymentEvent(
            Wallet.YAPE, amount, "Juan Perez", PaymentDirection.INCOMING,
            LocalDateTime.parse(at).atZone(lima).toInstant().toEpochMilli(), "raw",
        ),
        excluded = excluded,
    )

    private val family = Exclusion(ExclusionReason.FAMILY, null, 1L)
    private val payments = listOf(paid(20.0, "2026-12-21T10:00"), paid(50.0, "2026-12-21T11:00", family))

    @Test fun excludedPaymentNotInTotal() {
        assertEquals(20.0, VerificationEngine.total(payments), 0.001)
    }

    @Test fun excludedPaymentNotInDailyClose() {
        assertEquals(20.0, VerificationEngine.dailyClose(payments)[Wallet.YAPE]!!, 0.001)
    }

    @Test fun excludedNotInIncomeCsv() {
        val csv = IncomeCsv.build(payments, lima)
        assertFalse(csv.contains("50.00"))
        assertTrue(csv.contains("20.00"))
    }

    @Test fun excludedStaysInItsDay() {
        val late = paid(50.0, "2026-12-20T23:59", family)
        val days = DailyHistory.byDay(listOf(late, paid(20.0, "2026-12-21T08:00")), lima)
        val day20 = days.single { it.date == LocalDate.of(2026, 12, 20) }
        assertEquals(0.0, day20.total, 0.001)
        assertEquals(20.0, days.single { it.date == LocalDate.of(2026, 12, 21) }.total, 0.001)
    }
}
