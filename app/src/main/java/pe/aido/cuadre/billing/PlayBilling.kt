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
import java.util.concurrent.atomic.AtomicBoolean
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
    @Volatile private var details: ProductDetails? = null
    private val connecting = AtomicBoolean(false)
    /** Tokens verified OK in this process (guarded by [handling]); a token is never verified twice. */
    private val handled = mutableSetOf<String>()

    private val _offers = MutableStateFlow<List<Offer>>(emptyList())
    /** Plans to sell; empty when Play has no product or the server can't verify yet. */
    val offers: StateFlow<List<Offer>> = _offers

    private val _message = MutableStateFlow<ProMessage?>(null)
    val message: StateFlow<ProMessage?> = _message

    /** Connects (once) and, when connected, loads the plans and catches up on unacknowledged purchases. */
    fun start() {
        if (client.isReady) { scope.launch { restore() }; return }
        if (!connecting.compareAndSet(false, true)) return
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) {
                connecting.set(false)
                Log.i(TAG, "BillingClient setup: ${r.responseCode} ${r.debugMessage}")
                if (r.responseCode != BillingClient.BillingResponseCode.OK) return
                scope.launch { loadOffers(); restore() }
            }

            override fun onBillingServiceDisconnected() {
                connecting.set(false)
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

    /** Opens Play's purchase sheet. False (and a message) when it couldn't be opened. */
    fun launch(activity: Activity, offer: Offer): Boolean {
        val d = details
        val email = app.account.session.value?.email
        if (d == null || email == null) {
            _message.value = BillingRules.LAUNCH_FAILED
            return false
        }
        _message.value = null
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).setOfferToken(offer.offerToken).build()),
            )
            .setObfuscatedAccountId(BillingRules.obfuscatedAccountId(email))
            .build()
        val ok = client.launchBillingFlow(activity, params).responseCode == BillingClient.BillingResponseCode.OK
        if (!ok) _message.value = BillingRules.LAUNCH_FAILED
        return ok
    }

    /** The Pro screen closed: its last purchase line goes. */
    fun clearMessage() {
        _message.value = null
    }

    override fun onPurchasesUpdated(r: BillingResult, purchases: MutableList<Purchase>?) {
        when (r.responseCode) {
            BillingClient.BillingResponseCode.OK -> scope.launch { handling.withLock { purchases.orEmpty().forEach { handle(it, speak = true) } } }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch { restore() }
            else -> Log.i(TAG, "Purchase result: ${r.responseCode} ${r.debugMessage}") // cancelled etc.: nothing to say
        }
    }

    /** Verifies and acknowledges every PURCHASED, not-yet-acknowledged subscription. Needs a session. */
    suspend fun restore() {
        if (!client.isReady || app.account.session.value == null) return
        // Queried inside the lock, so it sees what a concurrent purchase just handled.
        handling.withLock {
            val result = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build())
            result.purchasesList.filter { !it.isAcknowledged }.forEach { handle(it, speak = false) }
        }
    }

    /** One purchase; call while holding [handling]. */
    private suspend fun handle(p: Purchase, speak: Boolean) {
        val session = app.account.session.value ?: return // stays unacknowledged; restore() after sign-in
        if (!BillingRules.shouldHandle(p.purchaseToken, handled)) return
        // Bought by another account on this phone: leave it unacknowledged for that account.
        if (!BillingRules.belongsTo(p.accountIdentifiers?.obfuscatedAccountId, session.email)) return
        when (BillingRules.purchaseAction(p.purchaseState == Purchase.PurchaseState.PURCHASED, p.purchaseState == Purchase.PurchaseState.PENDING)) {
            PurchaseAction.Pending -> _message.value = BillingRules.PENDING
            PurchaseAction.Ignore -> Unit
            PurchaseAction.Verify -> {
                val verify = withContext(Dispatchers.IO) { CuadreApi().verifyPlay(session.token, p.purchaseToken) }
                if (BillingRules.isUnconfigured(verify)) _offers.value = emptyList()
                if (speak || verify is CuadreApi.Result.Ok) _message.value = BillingRules.verifyMessage(verify)
                if (!BillingRules.shouldAcknowledge(verify)) return
                handled += p.purchaseToken
                app.applyEntitlement(verify, session)
                if (!p.isAcknowledged) {
                    val ack = client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
                    Log.i(TAG, "Acknowledge: ${ack.responseCode}")
                    // Not acknowledged: let the next restore() verify and acknowledge it again.
                    if (ack.responseCode != BillingClient.BillingResponseCode.OK) handled -= p.purchaseToken
                }
                app.refreshEntitlement()
            }
        }
    }

    private companion object {
        const val TAG = "PlayBilling"
    }
}
