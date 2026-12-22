package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pe.aido.cuadre.core.Exclusion
import pe.aido.cuadre.core.ExclusionReason
import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import pe.aido.cuadre.core.latestCounted
import pe.aido.cuadre.domain.PaymentDirection
import pe.aido.cuadre.domain.PaymentEvent
import pe.aido.cuadre.domain.Wallet

class LatestPaymentTest {

    private fun paid(amount: Double, at: Long, excluded: Exclusion? = null) = ConfirmedPayment(
        id = "$amount@$at",
        event = PaymentEvent(Wallet.YAPE, amount, "Ana Lopez", PaymentDirection.INCOMING, at, "raw"),
        excluded = excluded,
    )

    private val excluded = Exclusion(ExclusionReason.entries.first(), null, 0L)

    @Test fun emptyListHasNoLatest() {
        assertNull(latestCounted(emptyList()))
    }

    @Test fun skipsExcludedPayments() {
        val ten = paid(10.0, 1_000)
        assertEquals(ten, latestCounted(listOf(ten, paid(20.0, 2_000, excluded))))
    }

    @Test fun picksMostRecentRegardlessOfListOrder() {
        val newest = paid(30.0, 3_000)
        assertEquals(newest, latestCounted(listOf(paid(10.0, 1_000), newest, paid(20.0, 2_000))))
    }

    @Test fun allExcludedHasNoLatest() {
        assertNull(latestCounted(listOf(paid(10.0, 1_000, excluded))))
    }
}
