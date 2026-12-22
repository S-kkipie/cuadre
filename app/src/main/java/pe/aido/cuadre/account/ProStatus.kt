package pe.aido.cuadre.account

import pe.aido.cuadre.core.AnnounceQuota
import pe.aido.cuadre.sync.CuadreApi
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A line shown on the Pro screen; [success] paints it green. */
data class ProMessage(val text: String, val success: Boolean = false)

/** The words of the Pro screen that depend on the plan or on how the free trial went. */
object ProStatus {
    private val day = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-PE"))

    private fun until(e: Entitlement, zone: ZoneId): String =
        "hasta el " + Instant.ofEpochMilli(e.untilMillis ?: 0).atZone(zone).format(day)

    fun label(e: Entitlement, now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        if (e.isPro(now)) "Tienes Pro ${until(e, zone)}" else "Plan gratis: ${AnnounceQuota.FREE_DAILY} anuncios al día"

    /** What to tell the driver after tapping "Probar 7 días gratis". */
    fun trialMessage(r: CuadreApi.Result<Entitlement>, zone: ZoneId = ZoneId.systemDefault()): ProMessage = when (r) {
        is CuadreApi.Result.Ok -> activated(r.value, zone)
        is CuadreApi.Result.Rejected -> when (r.status) {
            409 -> ProMessage("Ya usaste tu prueba gratis")
            401 -> SESSION_EXPIRED
            else -> ProMessage("No se pudo activar la prueba. Inténtalo otra vez.")
        }
        is CuadreApi.Result.Failed -> OFFLINE
    }

    /** The server no longer takes our session: the driver must sign in again. */
    fun needsLogin(r: CuadreApi.Result<*>): Boolean = r is CuadreApi.Result.Rejected && r.status == 401

    fun activated(e: Entitlement, zone: ZoneId = ZoneId.systemDefault()) = ProMessage("Listo: tienes Pro ${until(e, zone)}", success = true)

    val SESSION_EXPIRED = ProMessage("Tu sesión venció. Entra otra vez.")
    val OFFLINE = ProMessage("Sin conexión. Revisa tu internet e inténtalo otra vez.")
}
