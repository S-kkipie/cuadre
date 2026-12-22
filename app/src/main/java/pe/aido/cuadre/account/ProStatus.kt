package pe.aido.cuadre.account

import pe.aido.cuadre.core.AnnounceQuota
import pe.aido.cuadre.sync.CuadreApi
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The words of the Pro screen that depend on the plan or on how the free trial went. */
object ProStatus {
    private val day = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-PE"))

    private fun until(e: Entitlement, zone: ZoneId): String =
        "hasta el " + Instant.ofEpochMilli(e.untilMillis ?: 0).atZone(zone).format(day)

    fun label(e: Entitlement, now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        if (e.isPro(now)) "Tienes Pro ${until(e, zone)}" else "Plan gratis: ${AnnounceQuota.FREE_DAILY} anuncios al día"

    /** What to tell the driver after tapping "Probar 7 días gratis". */
    fun trialMessage(r: CuadreApi.Result<Entitlement>, zone: ZoneId = ZoneId.systemDefault()): String = when (r) {
        is CuadreApi.Result.Ok -> "Listo: tienes Pro ${until(r.value, zone)}"
        is CuadreApi.Result.Rejected -> when (r.status) {
            409 -> "Ya usaste tu prueba gratis"
            401 -> "Tu sesión venció. Entra otra vez."
            else -> "No se pudo activar la prueba. Inténtalo otra vez."
        }
        is CuadreApi.Result.Failed -> "Sin conexión. Revisa tu internet e inténtalo otra vez."
    }
}
