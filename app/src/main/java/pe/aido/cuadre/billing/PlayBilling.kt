package pe.aido.cuadre.billing

import android.app.Activity
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pe.aido.cuadre.CuadreApp
import pe.aido.cuadre.account.ProMessage
import pe.aido.cuadre.billing.BillingRules.PurchaseAction
import pe.aido.cuadre.sync.CuadreApi

/**
 * Thin wrapper over Play's BillingClient for the `cuadre_pro` subscription. Decisions live in
 * [BillingRules]. A purchase is acknowledged only after the server verified it; one that isn't
 * stays unacknowledged and is retried on the next start ([restore]), so a paid purchase is never lost.
 */
class PlayBilling(private val app: CuadreApp) : PurchasesUpdatedListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val handling = Mutex()
    private val client = BillingClient.newBuilder(app)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()
    private var details: ProductDetails? = null

    private val _offers = MutableStateFlow<List<Offer>>(emptyList())
    /** Plans to sell; empty when Play has no product or the server can't verify yet. */
    val offers: StateFlow<List<Offer>> = _offers

    private val _message = MutableStateFlow<ProMessage?>(null)
    val message: StateFlow<ProMessage?> = _message

    /** Connects (once) and, when connected, loads the plans and catches up on unacknowledged purchases. */
    fun start() {
        if (client.isReady) { scope.launch { restore() }; return }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) {
                Log.i(TAG, "BillingClient setup: ${r.responseCode} ${r.debugMessage}")
                if (r.responseCode != BillingClient.BillingResponseCode.OK) return
                scope.launch { loadOffers(); restore() }
            }

            override fun onBillingServiceDisconnected() {
                Log.i(TAG, "BillingClient disconnected") // start() on the next app start reconnects.
            }
        })
    }

    private suspend fun loadOffers() {
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(BillingRules.PRODUCT_ID).setProductType(BillingClient.ProductType.SUBS).build()
        val result = client.queryProductDetails(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build())
        val d = result.productDetailsList?.firstOrNull()
        details = d
        val raw = d?.subscriptionOfferDetails.orEmpty().map { o ->
            PlanOffer(o.basePlanId, o.offerId, o.offerToken, o.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice.orEmpty())
        }
        _offers.value = BillingRules.offers(raw)
        Log.i(TAG, "Products: ${result.billingResult.responseCode}, offers: ${_offers.value.size}")
    }

    /** Opens Play's purchase sheet. False when the plan isn't available (nothing is shown). */
    fun launch(activity: Activity, offer: Offer): Boolean {
        val d = details ?: return false
        val email = app.account.session.value?.email ?: return false
        _message.value = null
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).setOfferToken(offer.offerToken).build()),
            )
            .setObfuscatedAccountId(BillingRules.obfuscatedAccountId(email))
            .build()
        return client.launchBillingFlow(activity, params).responseCode == BillingClient.BillingResponseCode.OK
    }

    override fun onPurchasesUpdated(r: BillingResult, purchases: MutableList<Purchase>?) {
        when (r.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases.orEmpty().forEach { p -> scope.launch { handle(p, speak = true) } }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch { restore() }
            else -> Log.i(TAG, "Purchase result: ${r.responseCode} ${r.debugMessage}") // cancelled etc.: nothing to say
        }
    }

    /** Verifies and acknowledges every PURCHASED, not-yet-acknowledged subscription. Needs a session. */
    suspend fun restore() {
        if (!client.isReady || app.account.session.value == null) return
        val result = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build())
        result.purchasesList.filter { !it.isAcknowledged }.forEach { handle(it, speak = false) }
    }

    private suspend fun handle(p: Purchase, speak: Boolean) = handling.withLock {
        when (BillingRules.purchaseAction(p.purchaseState == Purchase.PurchaseState.PURCHASED, p.purchaseState == Purchase.PurchaseState.PENDING)) {
            PurchaseAction.Pending -> _message.value = BillingRules.PENDING
            PurchaseAction.Ignore -> Unit
            PurchaseAction.Verify -> {
                // Without a session it stays unacknowledged; restore() after sign-in picks it up.
                val token = app.account.session.value?.token ?: return@withLock
                val verify = withContext(Dispatchers.IO) { CuadreApi().verifyPlay(token, p.purchaseToken) }
                if (BillingRules.isUnconfigured(verify)) _offers.value = emptyList()
                if (speak || verify is CuadreApi.Result.Ok) _message.value = BillingRules.verifyMessage(verify)
                if (!BillingRules.shouldAcknowledge(verify)) return@withLock
                app.applyEntitlement(verify)
                if (!p.isAcknowledged) {
                    val ack = client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
                    Log.i(TAG, "Acknowledge: ${ack.responseCode}") // failed → retried by the next restore()
                }
                app.refreshEntitlement()
            }
        }
    }

    private companion object {
        const val TAG = "PlayBilling"
    }
}
