package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.aido.cuadre.core.AppFilter
import pe.aido.cuadre.core.DailyGoal
import pe.aido.cuadre.core.DateRange
import pe.aido.cuadre.core.Exclusion
import pe.aido.cuadre.core.FixGuide
import pe.aido.cuadre.core.HistoryFilter
import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import pe.aido.cuadre.domain.PaymentDirection
import pe.aido.cuadre.domain.PaymentEvent
import pe.aido.cuadre.domain.Wallet
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class GoalFilterGuideTest {
    private val lima = ZoneId.of("America/Lima")

    private fun paid(amount: Double, at: String, wallet: Wallet = Wallet.YAPE, excluded: Boolean = false) = ConfirmedPayment(
        id = "$amount@$at@$wallet",
        event = PaymentEvent(
            wallet, amount, null, PaymentDirection.INCOMING,
            LocalDateTime.parse(at).atZone(lima).toInstant().toEpochMilli(), "raw",
        ),
        excluded = if (excluded) Exclusion(reason = pe.aido.cuadre.core.ExclusionReason.OTHER, note = null, atMillis = 0L) else null,
    )

    @Test fun goalProgressHalfway() {
        val p = DailyGoal.progress(180.0, 25_000)!!
        assertEquals(0.72f, p.fraction, 0.001f)
        assertEquals(70.0, p.remaining, 0.001)
        assertFalse(p.reached)
    }

    @Test fun goalReachedNeverNegative() {
        val p = DailyGoal.progress(300.0, 25_000)!!
        assertEquals(1f, p.fraction, 0.0f)
        assertEquals(0.0, p.remaining, 0.0)
        assertTrue(p.reached)
    }

    @Test fun noGoalIsNull() {
        assertNull(DailyGoal.progress(10.0, 0))
        assertNull(DailyGoal.progress(10.0, -5))
    }

    @Test fun weekStartingMondayIsOnlyToday() {
        val monday = LocalDate.of(2026, 12, 28)
        assertEquals(monday..monday, HistoryFilter.bounds(DateRange.ThisWeek, monday))
        val thursday = LocalDate.of(2026, 12, 31)
        assertEquals(monday..thursday, HistoryFilter.bounds(DateRange.ThisWeek, thursday))
    }

    @Test fun monthFirstDayIsOnlyToday() {
        val first = LocalDate.of(2026, 12, 1)
        assertEquals(first..first, HistoryFilter.bounds(DateRange.ThisMonth, first))
    }

    @Test fun plinFilterCountsEveryPlinBank() {
        val today = LocalDate.of(2026, 12, 31)
        val list = listOf(
            paid(10.0, "2026-12-31T10:00", Wallet.YAPE),
            paid(5.0, "2026-12-31T11:00", Wallet.PLIN_BBVA),
            paid(7.0, "2026-12-31T12:00", Wallet.PLIN_INTERBANK),
            paid(9.0, "2026-12-30T12:00", Wallet.PLIN_BBVA),
        )
        val plin = HistoryFilter.apply(list, DateRange.Today, AppFilter.PLIN, today, lima)
        assertEquals(setOf(5.0, 7.0), plin.map { it.event.amount }.toSet())
    }

    @Test fun splitIgnoresExcluded() {
        val s = HistoryFilter.split(
            listOf(
                paid(10.0, "2026-12-31T10:00", Wallet.YAPE),
                paid(50.0, "2026-12-31T10:05", Wallet.YAPE, excluded = true),
                paid(4.0, "2026-12-31T11:00", Wallet.PLIN_BBVA),
            ),
        )
        assertEquals(10.0, s.yape, 0.0)
        assertEquals(4.0, s.plin, 0.0)
    }

    @Test fun brandDetection() {
        assertEquals(FixGuide.Brand.SAMSUNG, FixGuide.brandOf("samsung"))
        assertEquals(FixGuide.Brand.XIAOMI, FixGuide.brandOf("Redmi"))
        assertEquals(FixGuide.Brand.XIAOMI, FixGuide.brandOf("POCO"))
        assertEquals(FixGuide.Brand.OTHER, FixGuide.brandOf("motorola"))
    }

    @Test fun batteryStepsNameTheApp() {
        val steps = FixGuide.batterySteps(FixGuide.Brand.SAMSUNG, "Yape")
        assertEquals(3, steps.size)
        assertTrue(steps.any { "Sin restricciones" in it })
        assertTrue(FixGuide.batterySteps(FixGuide.Brand.OTHER, "Yape").isNotEmpty())
    }
}
