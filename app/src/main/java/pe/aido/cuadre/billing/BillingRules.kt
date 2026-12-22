package pe.aido.cuadre.billing

import pe.aido.cuadre.account.Entitlement
import pe.aido.cuadre.account.ProMessage
import pe.aido.cuadre.account.ProStatus
import pe.aido.cuadre.sync.CuadreApi
import java.security.MessageDigest
import java.util.Locale

/** One subscription option of `cuadre_pro` as Play describes it (a base plan, or an offer on it). */
data class PlanOffer(val basePlanId: String, val offerId: String?, val offerToken: String, val formattedPrice: String)

/** A plan button: Play's own price and its period, e.g. "S/ 9.90 al mes". */
data class Offer(val basePlanId: String, val offerToken: String, val formattedPrice: String, val period: String) {
    val label: String get() = "$formattedPrice $period"
}

/** The decisions of the Play purchase flow, kept apart from BillingClient so they can be tested. */
object BillingRules {
    const val PRODUCT_ID = "cuadre_pro"
    private val periods = linkedMapOf("mensual" to "al mes", "anual" to "al año")

    val PENDING = ProMessage("Tu pago está pendiente")
    private val NOT_CONFIRMED = ProMessage("No pudimos confirmar la compra. Intenta otra vez.")

    /** Base plans `mensual` then `anual`, without promo offers; anything else is ignored. */
    fun offers(raw: List<PlanOffer>): List<Offer> = periods.mapNotNull { (plan, period) ->
        raw.firstOrNull { it.basePlanId == plan && it.offerId == null }?.let { Offer(plan, it.offerToken, it.formattedPrice, period) }
    }

    /** Acknowledge (keep the money) only when the server verified the purchase and gave Pro. */
    fun shouldAcknowledge(verify: CuadreApi.Result<Entitlement>): Boolean = verify is CuadreApi.Result.Ok

    /** The server has no Play credentials yet (`billing_unconfigured`): don't sell. */
    fun isUnconfigured(verify: CuadreApi.Result<*>): Boolean = verify is CuadreApi.Result.Rejected && verify.status == 503

    fun verifyMessage(verify: CuadreApi.Result<Entitlement>): ProMessage = when (verify) {
        is CuadreApi.Result.Ok -> ProStatus.activated(verify.value)
        is CuadreApi.Result.Rejected -> when (verify.status) {
            409 -> ProMessage("Esta compra ya está en otra cuenta")
            401 -> ProStatus.SESSION_EXPIRED
            else -> NOT_CONFIRMED
        }
        is CuadreApi.Result.Failed -> ProStatus.OFFLINE
    }

    enum class PurchaseAction { Verify, Pending, Ignore }

    /** PURCHASED goes to the server; PENDING waits (not paid yet); anything else is left alone. */
    fun purchaseAction(purchased: Boolean, pending: Boolean): PurchaseAction = when {
        purchased -> PurchaseAction.Verify
        pending -> PurchaseAction.Pending
        else -> PurchaseAction.Ignore
    }

    /** Ties a purchase to the account without sending the email: SHA-256 hex (64 chars, Play's limit). */
    fun obfuscatedAccountId(email: String): String =
        MessageDigest.getInstance("SHA-256").digest(email.trim().lowercase(Locale.ROOT).toByteArray())
            .joinToString("") { "%02x".format(it) }

    data class Visibility(val trial: Boolean, val plans: Boolean, val placeholder: Boolean)

    /** What the Pro screen shows: nothing to buy while Pro; plans only when Play gave offers. */
    fun visibility(e: Entitlement, now: Long, hasOffers: Boolean): Visibility {
        val free = !e.isPro(now)
        return Visibility(trial = free && e.trialAvailable, plans = free && hasOffers, placeholder = free && !hasOffers)
    }
}
