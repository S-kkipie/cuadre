package pe.aido.cuadre.core

import pe.aido.cuadre.domain.PaymentEvent
import pe.aido.cuadre.domain.Wallet
import kotlin.math.abs

/**
 * Deterministic trust layer. A payment is "real" because it arrived through the system
 * notification listener — a screenshot never reaches here. This engine's only jobs are to
 * reject non-income and to collapse duplicate notifications for the same payment.
 */
object VerificationEngine {

    /** Two events are the same payment if same wallet + amount + name and within this window (a shared security code overrides it). */
    const val DEDUPE_WINDOW_MILLIS = 60_000L

    /** Yape repeats the same security code if the notification is re-posted, even hours later. */
    const val CODE_DEDUPE_WINDOW_MILLIS = 12 * 60 * 60_000L

    data class ConfirmedPayment(
        val id: String,
        val event: PaymentEvent,
        /** Name of the store phone that captured it ("Caja 2"); null when captured on this one. */
        val fromDevice: String? = null,
        /** Marked "No es un cobro": shown struck through, never counted. */
        val excluded: Exclusion? = null,
    )

    /** Accept an incoming event unless it duplicates one already confirmed. */
    fun confirm(event: PaymentEvent, existing: List<ConfirmedPayment>): ConfirmedPayment? {
        if (!event.isUsableIncome) return null
        if (existing.any { isSamePayment(it.event, event) }) return null
        return ConfirmedPayment(id = idFor(event), event = event)
    }

    /**
     * With a security code on both events, the code decides: same wallet, amount and code within
     * [CODE_DEDUPE_WINDOW_MILLIS] is the same payment unless both names are known and differ;
     * different codes never are. Without a code
     * on either side: same wallet, amount and name within [DEDUPE_WINDOW_MILLIS].
     */
    fun isSamePayment(a: PaymentEvent, b: PaymentEvent): Boolean {
        if (a.wallet != b.wallet || abs(a.amount - b.amount) >= 0.005) return false
        val dt = abs(a.postedAtMillis - b.postedAtMillis)
        val codeA = a.securityCode
        val codeB = b.securityCode
        if (codeA != null && codeB != null) {
            // Codes are only 3 digits: two passengers can share one, so a different name is a different payment.
            val sameOrUnknownPayer = a.counterparty == null || b.counterparty == null ||
                normalize(a.counterparty) == normalize(b.counterparty)
            return codeA == codeB && dt <= CODE_DEDUPE_WINDOW_MILLIS && sameOrUnknownPayer
        }
        return dt <= DEDUPE_WINDOW_MILLIS && normalize(a.counterparty) == normalize(b.counterparty)
    }

    private fun normalize(name: String?): String = name?.trim()?.lowercase() ?: ""

    private fun idFor(e: PaymentEvent): String =
        "${e.wallet.name}:${"%.2f".format(e.amount)}:${e.postedAtMillis}"

    /** Daily close: total confirmed income, broken down by wallet. */
    fun dailyClose(payments: List<ConfirmedPayment>): Map<Wallet, Double> =
        payments.filter { it.excluded == null }.groupBy { it.event.wallet }
            .mapValues { (_, list) -> list.sumOf { it.event.amount } }

    fun total(payments: List<ConfirmedPayment>): Double =
        payments.filter { it.excluded == null }.sumOf { it.event.amount }
}

/** The most recent payment that still counts (not marked "No es un cobro"), or null. */
fun latestCounted(payments: List<VerificationEngine.ConfirmedPayment>): VerificationEngine.ConfirmedPayment? =
    payments.filter { it.excluded == null }.maxByOrNull { it.event.postedAtMillis }
