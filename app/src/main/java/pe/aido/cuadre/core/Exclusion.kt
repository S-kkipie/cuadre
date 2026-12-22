package pe.aido.cuadre.core

/** Why money that arrived is not a fare. Stored by name. */
enum class ExclusionReason(val label: String) {
    REFUND("Me devolvieron plata"),
    FAMILY("Familia o amigo"),
    LOAN("Préstamo"),
    OTHER("Otro"),
}

/** A payment the driver marked "No es un cobro": kept in history, left out of totals and exports. */
data class Exclusion(val reason: ExclusionReason, val note: String?, val atMillis: Long)
