package pe.aido.cuadre

import android.app.Application
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pe.aido.cuadre.account.Account
import pe.aido.cuadre.account.Entitlement
import pe.aido.cuadre.account.EntitlementState
import pe.aido.cuadre.account.PrefsEntitlementStorage
import pe.aido.cuadre.billing.PlayBilling
import pe.aido.cuadre.sync.CuadreApi
import pe.aido.cuadre.alerts.PaymentAlerts
import pe.aido.cuadre.alerts.PaymentVoice
import pe.aido.cuadre.data.Prefs
import pe.aido.cuadre.data.UseMode
import pe.aido.cuadre.core.VerificationEngine.ConfirmedPayment
import pe.aido.cuadre.data.CuadreDatabase
import pe.aido.cuadre.data.MIGRATION_1_2
import pe.aido.cuadre.data.MIGRATION_2_3
import pe.aido.cuadre.data.MIGRATION_3_4
import pe.aido.cuadre.data.MIGRATION_4_5
import pe.aido.cuadre.data.MIGRATION_5_6
import pe.aido.cuadre.data.PaymentRepository
import pe.aido.cuadre.domain.PaymentEvent
import pe.aido.cuadre.sync.StoreLink
import pe.aido.cuadre.sync.SyncCodec
import pe.aido.cuadre.sync.PushRegisterWorker
import pe.aido.cuadre.sync.SyncWorker

class CuadreApp : Application() {
    companion object {
        /** Store linking, sync and push are hidden for now; their code and saved data stay. */
        const val storesEnabled = false
    }

    val database: CuadreDatabase by lazy {
        Room.databaseBuilder(this, CuadreDatabase::class.java, "cuadre.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()
    }
    val repository: PaymentRepository by lazy { PaymentRepository(database.paymentDao()) }
    val prefs: Prefs by lazy { Prefs(this) }
    val alerts: PaymentAlerts by lazy { PaymentAlerts(this, prefs, PaymentVoice(this), isPro = { isPro(System.currentTimeMillis()) }) }

    override fun onCreate() {
        super.onCreate()
        alerts.createChannel()
        // Signing out (or a dead session) drops back to Gratis and forgets the cached plan.
        appScope.launch { account.session.collect { if (it == null) entitlementState.reset() else entitlementState.switchTo(it.email) } }
        // A sign-in after launch brings its plan (the launch itself is refreshed by MainActivity).
        appScope.launch { account.session.drop(1).collect { if (it != null) { refreshEntitlement(); billing.restore() } } }
        // Installs from before the first-screen choice: infer the mode they were already using.
        if (prefs.mode.value == null) {
            when {
                account.session.value != null -> prefs.setMode(UseMode.OWNER)
                storeLink.link.value != null -> prefs.setMode(UseMode.WORKER)
                prefs.onboarded.value -> prefs.setMode(UseMode.LOCAL)
            }
        }
        // FCM tokens rotate; re-announce ours to the store on every start while linked.
        if (storesEnabled && storeLink.link.value != null) PushRegisterWorker.enqueue(this)
    }

    /** Google Play subscription; started by MainActivity on every start. */
    val billing: PlayBilling by lazy { PlayBilling(this) }

    val storeLink: StoreLink by lazy { StoreLink(this) }
    val account: Account by lazy { Account(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val entitlementState: EntitlementState by lazy { EntitlementState(PrefsEntitlementStorage(this), account.session.value?.email) }

    /** The account's plan; [Entitlement.FREE] without a session. Cached for offline use. */
    val entitlement: StateFlow<Entitlement> get() = entitlementState.current

    fun isPro(now: Long): Boolean = account.session.value != null && entitlement.value.isPro(now)

    /**
     * Asks the server for the plan. No session → Gratis; a network error keeps the cached plan.
     * A 401 also keeps session and cache: the sign-in flow owns session expiry, and a stale plan
     * is still bounded by its `until`.
     */
    suspend fun refreshEntitlement() {
        val session = account.session.value ?: return entitlementState.reset()
        val result = withContext(Dispatchers.IO) { CuadreApi().entitlement(session.token) }
        entitlementState.apply(result, session, account.session.value)
    }

    /**
     * Stores a plan the server just returned (trial started, purchase verified) for [owner], the
     * session captured before the request: dropped if another account signed in meanwhile.
     */
    fun applyEntitlement(result: CuadreApi.Result<Entitlement>, owner: SyncCodec.Session) {
        entitlementState.apply(result, owner, account.session.value, keepPlayBilling = true)
    }

    /** Store a parsed event and, if the core confirms it as a new payment, announce and share it. */
    suspend fun capture(event: PaymentEvent): ConfirmedPayment? =
        repository.onEvent(event)?.also {
            alerts.announce(it)
            shareWithStore()
        }

    suspend fun addCash(amount: Double, atMillis: Long): ConfirmedPayment =
        repository.addCash(amount, atMillis).also { shareWithStore() }

    /**
     * A payment another phone of the store confirmed (via push). Stored under the same id, so it
     * is never doubled; announced like a local one (full-screen / notification / voice).
     */
    suspend fun receiveFromStore(remote: SyncCodec.RemotePayment) {
        if (!storesEnabled) return
        if (repository.insertRemote(remote.payment)) alerts.announce(remote.payment)
    }

    private fun shareWithStore() {
        if (storesEnabled && storeLink.link.value != null) SyncWorker.enqueue(this)
    }
}

val Context.cuadre: CuadreApp
    get() = applicationContext as CuadreApp

val Context.repository: PaymentRepository
    get() = cuadre.repository
