package pe.aido.cuadre.account

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import pe.aido.cuadre.sync.CuadreApi
import pe.aido.cuadre.sync.SyncCodec

/**
 * What the account's plan allows. [untilMillis] is when Pro ends; Pro is computed locally from it.
 * [playBilling]: the server can verify Google Play purchases (only then the app sells plans).
 */
data class Entitlement(val untilMillis: Long?, val source: String?, val trialAvailable: Boolean, val playBilling: Boolean = false) {
    fun isPro(now: Long): Boolean = (untilMillis ?: 0) > now

    companion object {
        val FREE = Entitlement(null, null, true)
    }
}

/** Where the last known [Entitlement] survives restarts and offline use, kept per account email. */
interface EntitlementStorage {
    fun load(email: String?): Entitlement?
    fun save(e: Entitlement, email: String)
    fun clear()
}

class PrefsEntitlementStorage(private val sp: SharedPreferences) : EntitlementStorage {
    constructor(context: Context) : this(context.getSharedPreferences("entitlement", Context.MODE_PRIVATE))

    override fun load(email: String?): Entitlement? {
        if (email == null || sp.getString("email", null) != email || !sp.contains("trialAvailable")) return null
        return Entitlement(
            untilMillis = if (sp.contains("until")) sp.getLong("until", 0) else null,
            source = sp.getString("source", null),
            trialAvailable = sp.getBoolean("trialAvailable", true),
            playBilling = sp.getBoolean("playBilling", false),
        )
    }

    override fun save(e: Entitlement, email: String) {
        sp.edit().apply {
            clear()
            putString("email", email)
            e.untilMillis?.let { putLong("until", it) }
            e.source?.let { putString("source", it) }
            putBoolean("trialAvailable", e.trialAvailable)
            putBoolean("playBilling", e.playBilling)
        }.apply()
    }

    override fun clear() {
        sp.edit().clear().apply()
    }
}

/** Current plan, cached. A failed refresh keeps what we knew; sign-out goes back to [Entitlement.FREE]. */
class EntitlementState(private val storage: EntitlementStorage, email: String?) {
    private val _current = MutableStateFlow(storage.load(email) ?: Entitlement.FREE)
    val current: StateFlow<Entitlement> = _current

    /**
     * Applies the server's answer for [owner]. Dropped unless [owner] is still the signed-in
     * [current] session (a sign-out or account switch during the request must not resurrect a plan).
     * Anything but Ok leaves the cache alone. [keepPlayBilling]: the answer (trial, purchase
     * verify) doesn't carry `playBilling`, so the one we knew stays.
     */
    fun apply(result: CuadreApi.Result<Entitlement>, owner: SyncCodec.Session, current: SyncCodec.Session?, keepPlayBilling: Boolean = false) {
        if (result !is CuadreApi.Result.Ok || current?.token != owner.token) return
        val e = if (keepPlayBilling) result.value.copy(playBilling = _current.value.playBilling) else result.value
        storage.save(e, owner.email)
        _current.value = e
    }

    /** The signed-in account changed: show its cached plan, or Gratis. */
    fun switchTo(email: String?) {
        _current.value = storage.load(email) ?: Entitlement.FREE
    }

    fun reset() {
        storage.clear()
        _current.value = Entitlement.FREE
    }
}
