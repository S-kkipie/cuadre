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

    /**
     * What the Pro screen shows: nothing to buy while Pro; plans only signed in, when the server can
     * verify Play purchases ([Entitlement.playBilling]) and Play gave offers. Else the placeholder.
     */
    fun visibility(e: Entitlement, now: Long, signedIn: Boolean, hasOffers: Boolean): Visibility {
        val free = !e.isPro(now)
        val plans = free && signedIn && e.playBilling && hasOffers
        return Visibility(trial = free && e.trialAvailable, plans = plans, placeholder = free && !plans)
    }

    sealed interface PendingPlan {
        data object Wait : PendingPlan
        data object Clear : PendingPlan
        data class Launch(val offer: Offer) : PendingPlan
    }

    /**
     * A plan picked before sign-in ([planId]). Nothing happens until the first entitlement refresh
     * after sign-in ([refreshed]); then it is bought only if [visibility] still shows plans. Already
     * Pro, Play not sold, or a plan Play doesn't offer → dropped; offers still loading → wait.
     */
    fun pendingPlan(planId: String?, refreshed: Boolean, e: Entitlement, now: Long, signedIn: Boolean, offers: List<Offer>): PendingPlan {
        if (planId == null || !signedIn || !refreshed) return PendingPlan.Wait
        if (e.isPro(now) || !e.playBilling) return PendingPlan.Clear
        if (!visibility(e, now, signedIn, offers.isNotEmpty()).plans) return PendingPlan.Wait
        return offers.firstOrNull { it.basePlanId == planId }?.let { PendingPlan.Launch(it) } ?: PendingPlan.Clear
    }

    /** A purchase token is verified at most once per process. */
    fun shouldHandle(purchaseToken: String, handled: Set<String>): Boolean = purchaseToken !in handled

    /** False when the purchase carries another account's id: leave it for that account. */
    fun belongsTo(purchaseAccountId: String?, email: String): Boolean =
        purchaseAccountId == null || purchaseAccountId == obfuscatedAccountId(email)

    val LAUNCH_FAILED = ProMessage("No pudimos abrir el pago. Intenta otra vez.")
}
