package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.aido.cuadre.account.Entitlement
import pe.aido.cuadre.billing.BillingRules
import pe.aido.cuadre.billing.BillingRules.PurchaseAction
import pe.aido.cuadre.billing.Offer
import pe.aido.cuadre.billing.PlanOffer
import pe.aido.cuadre.sync.CuadreApi

class BillingRulesTest {
    private val ent = Entitlement(Long.MAX_VALUE, "play", false)

    // shouldAcknowledge: only a verified (200) purchase is ever acknowledged.
    @Test fun acknowledgesOnlyOnOk() {
        assertTrue(BillingRules.shouldAcknowledge(CuadreApi.Result.Ok(ent)))
        for (s in listOf(400, 401, 409, 500, 503)) assertFalse(BillingRules.shouldAcknowledge(CuadreApi.Result.Rejected(s)))
        assertFalse(BillingRules.shouldAcknowledge(CuadreApi.Result.Failed("timeout")))
    }

    @Test fun verifyMessages() {
        assertEquals("Esta compra ya está en otra cuenta", BillingRules.verifyMessage(CuadreApi.Result.Rejected(409, "play_purchase_taken")).text)
        for (code in listOf("play_purchase_inactive", "play_product_mismatch", "play_purchase_invalid"))
            assertEquals("No pudimos confirmar la compra. Intenta otra vez.", BillingRules.verifyMessage(CuadreApi.Result.Rejected(400, code)).text)
        assertEquals("No pudimos confirmar la compra. Intenta otra vez.", BillingRules.verifyMessage(CuadreApi.Result.Rejected(503)).text)
        assertEquals("Tu sesión venció. Entra otra vez.", BillingRules.verifyMessage(CuadreApi.Result.Rejected(401)).text)
        assertFalse(BillingRules.verifyMessage(CuadreApi.Result.Failed("x")).success)
        val ok = BillingRules.verifyMessage(CuadreApi.Result.Ok(Entitlement(0, "play", false)))
        assertTrue(ok.success)
        assertTrue(ok.text.startsWith("Listo: tienes Pro"))
    }

    @Test fun unconfiguredOnlyOn503() {
        assertTrue(BillingRules.isUnconfigured(CuadreApi.Result.Rejected(503, "billing_unconfigured")))
        assertFalse(BillingRules.isUnconfigured(CuadreApi.Result.Rejected(400)))
        assertFalse(BillingRules.isUnconfigured(CuadreApi.Result.Ok(ent)))
    }

    @Test fun purchaseActions() {
        assertEquals(PurchaseAction.Verify, BillingRules.purchaseAction(purchased = true, pending = false))
        assertEquals(PurchaseAction.Pending, BillingRules.purchaseAction(purchased = false, pending = true))
        assertEquals(PurchaseAction.Ignore, BillingRules.purchaseAction(purchased = false, pending = false))
        assertEquals("Tu pago está pendiente", BillingRules.PENDING.text)
        assertFalse(BillingRules.PENDING.success)
    }

    // Offers: base plans only (no promo offerId), mensual before anual, Play's price as-is.
    @Test fun mapsBasePlansInOrder() {
        val raw = listOf(
            PlanOffer("anual", null, "tokA", "S/ 99.90"),
            PlanOffer("mensual", "promo", "tokP", "S/ 1.00"),
            PlanOffer("mensual", null, "tokM", "S/ 9.90"),
            PlanOffer("semanal", null, "tokS", "S/ 3.00"),
        )
        assertEquals(
            listOf(Offer("mensual", "tokM", "S/ 9.90", "al mes"), Offer("anual", "tokA", "S/ 99.90", "al año")),
            BillingRules.offers(raw),
        )
    }

    @Test fun noProductsNoOffers() = assertEquals(emptyList<Offer>(), BillingRules.offers(emptyList()))

    @Test fun offerLabel() = assertEquals("S/ 9.90 al mes", Offer("mensual", "t", "S/ 9.90", "al mes").label)

    @Test fun accountIdIsSha256OfLowercasedEmail() {
        val id = BillingRules.obfuscatedAccountId(" Ana@X.pe ")
        assertEquals("bfaa1003180927e252b233a65968c0428be5e5019045b86694516211faa6356a", id)
    }

    // Pro screen visibility: plans only signed in, with Play verification on and offers from Play.
    private val sellable = Entitlement(null, null, true, playBilling = true)

    @Test fun signedInWithPlayBillingAndOffersShowsPlans() {
        val v = BillingRules.visibility(sellable, 0, signedIn = true, hasOffers = true)
        assertTrue(v.trial); assertTrue(v.plans); assertFalse(v.placeholder)
    }

    @Test fun signedOutShowsTrialAndPlaceholder() {
        val v = BillingRules.visibility(sellable, 0, signedIn = false, hasOffers = true)
        assertTrue(v.trial); assertFalse(v.plans); assertTrue(v.placeholder)
    }

    @Test fun serverWithoutPlayBillingShowsPlaceholder() {
        val v = BillingRules.visibility(Entitlement(null, null, true, playBilling = false), 0, signedIn = true, hasOffers = true)
        assertFalse(v.plans); assertTrue(v.placeholder)
    }

    @Test fun noOffersShowsPlaceholder() {
        val v = BillingRules.visibility(sellable, 0, signedIn = true, hasOffers = false)
        assertTrue(v.trial); assertFalse(v.plans); assertTrue(v.placeholder)
    }

    @Test fun usedTrialHidesTrial() =
        assertFalse(BillingRules.visibility(Entitlement(null, null, false, playBilling = true), 0, signedIn = true, hasOffers = true).trial)

    @Test fun proHidesEverything() {
        val v = BillingRules.visibility(Entitlement(10, "play", true, playBilling = true), 5, signedIn = true, hasOffers = true)
        assertFalse(v.trial); assertFalse(v.plans); assertFalse(v.placeholder)
    }

    // One purchase token is verified once per process (no double verify, no second "Listo").
    @Test fun handlesEachTokenOnce() {
        assertTrue(BillingRules.shouldHandle("t1", emptySet()))
        assertFalse(BillingRules.shouldHandle("t1", setOf("t1")))
        assertTrue(BillingRules.shouldHandle("t2", setOf("t1")))
    }

    // A purchase made for another account on this phone is left alone (never verified or acknowledged here).
    @Test fun purchaseBelongsToCurrentAccount() {
        val mine = BillingRules.obfuscatedAccountId("ana@x.pe")
        assertTrue(BillingRules.belongsTo(mine, "Ana@x.pe"))
        assertTrue(BillingRules.belongsTo(null, "ana@x.pe")) // bought without an id: the server decides
        assertFalse(BillingRules.belongsTo(BillingRules.obfuscatedAccountId("luis@x.pe"), "ana@x.pe"))
    }

    // Plan chosen before sign-in: bought only after the post-sign-in refresh, and only if still sellable.
    private val freeSellable = Entitlement(null, null, true, playBilling = true)
    private val mensual = Offer("mensual", "tok", "S/ 9.90", "al mes")

    @Test fun pendingPlanWaitsForTheRefresh() {
        assertEquals(BillingRules.PendingPlan.Wait, BillingRules.pendingPlan("mensual", refreshed = false, freeSellable, 0, signedIn = true, listOf(mensual)))
        assertEquals(BillingRules.PendingPlan.Wait, BillingRules.pendingPlan("mensual", refreshed = true, freeSellable, 0, signedIn = false, listOf(mensual)))
        assertEquals(BillingRules.PendingPlan.Wait, BillingRules.pendingPlan(null, refreshed = true, freeSellable, 0, signedIn = true, listOf(mensual)))
    }

    @Test fun pendingPlanLaunchesWhenSellable() {
        assertEquals(BillingRules.PendingPlan.Launch(mensual), BillingRules.pendingPlan("mensual", refreshed = true, freeSellable, 0, signedIn = true, listOf(mensual)))
    }

    @Test fun pendingPlanWaitsForOffersToLoad() {
        assertEquals(BillingRules.PendingPlan.Wait, BillingRules.pendingPlan("mensual", refreshed = true, freeSellable, 0, signedIn = true, emptyList()))
    }

    @Test fun pendingPlanClearsWhenAlreadyProOrNotSold() {
        val pro = freeSellable.copy(untilMillis = 1_000)
        assertEquals(BillingRules.PendingPlan.Clear, BillingRules.pendingPlan("mensual", refreshed = true, pro, 0, signedIn = true, listOf(mensual)))
        val noPlay = freeSellable.copy(playBilling = false)
        assertEquals(BillingRules.PendingPlan.Clear, BillingRules.pendingPlan("mensual", refreshed = true, noPlay, 0, signedIn = true, listOf(mensual)))
        assertEquals(BillingRules.PendingPlan.Clear, BillingRules.pendingPlan("anual", refreshed = true, freeSellable, 0, signedIn = true, listOf(mensual)))
    }
}
