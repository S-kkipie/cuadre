package pe.aido.cuadre.account

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import pe.aido.cuadre.sync.CuadreApi

/** What the account's plan allows. [untilMillis] is when Pro ends; Pro is computed locally from it. */
data class Entitlement(val untilMillis: Long?, val source: String?, val trialAvailable: Boolean) {
    fun isPro(now: Long): Boolean = (untilMillis ?: 0) > now

    companion object {
        val FREE = Entitlement(null, null, true)
    }
}

/** Where the last known [Entitlement] survives restarts and offline use. */
interface EntitlementStorage {
    fun load(): Entitlement?
    fun save(e: Entitlement)
    fun clear()
}

class PrefsEntitlementStorage(private val sp: SharedPreferences) : EntitlementStorage {
    constructor(context: Context) : this(context.getSharedPreferences("entitlement", Context.MODE_PRIVATE))

    override fun load(): Entitlement? {
        if (!sp.contains("trialAvailable")) return null
        return Entitlement(
            untilMillis = if (sp.contains("until")) sp.getLong("until", 0) else null,
            source = sp.getString("source", null),
            trialAvailable = sp.getBoolean("trialAvailable", true),
        )
    }

    override fun save(e: Entitlement) {
        sp.edit().apply {
            clear()
            e.untilMillis?.let { putLong("until", it) }
            e.source?.let { putString("source", it) }
            putBoolean("trialAvailable", e.trialAvailable)
        }.apply()
    }

    override fun clear() {
        sp.edit().clear().apply()
    }
}

/** Current plan, cached. A failed refresh keeps what we knew; sign-out goes back to [Entitlement.FREE]. */
class EntitlementState(private val storage: EntitlementStorage) {
    private val _current = MutableStateFlow(storage.load() ?: Entitlement.FREE)
    val current: StateFlow<Entitlement> = _current

    /** Applies the server's answer (refresh, trial, purchase). Anything but Ok leaves the cache alone. */
    fun apply(result: CuadreApi.Result<Entitlement>) {
        if (result is CuadreApi.Result.Ok) {
            storage.save(result.value)
            _current.value = result.value
        }
    }

    fun reset() {
        storage.clear()
        _current.value = Entitlement.FREE
    }
}
