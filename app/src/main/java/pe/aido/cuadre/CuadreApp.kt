package pe.aido.cuadre

import android.app.Application
import android.content.Context
import androidx.room.Room
import pe.aido.cuadre.account.Account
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
    val alerts: PaymentAlerts by lazy { PaymentAlerts(this, prefs, PaymentVoice(this)) }

    override fun onCreate() {
        super.onCreate()
        alerts.createChannel()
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

    val storeLink: StoreLink by lazy { StoreLink(this) }
    val account: Account by lazy { Account(this) }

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
