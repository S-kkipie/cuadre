package pe.aido.cuadre.core

/**
 * What to tap in the phone's own settings for each fix. Battery screens differ by brand, so the
 * steps do too; anything unknown gets the generic wording.
 */
object FixGuide {
    enum class Brand { SAMSUNG, XIAOMI, OTHER }

    fun brandOf(manufacturer: String): Brand = when (manufacturer.trim().lowercase()) {
        "samsung" -> Brand.SAMSUNG
        "xiaomi", "redmi", "poco" -> Brand.XIAOMI
        else -> Brand.OTHER
    }

    fun batterySteps(brand: Brand, appLabel: String): List<String> = when (brand) {
        Brand.SAMSUNG -> listOf(
            "Se abre la información de $appLabel",
            "Toca Batería",
            "Elige Sin restricciones y vuelve a Cuadre",
        )
        Brand.XIAOMI -> listOf(
            "Se abre la información de $appLabel",
            "Toca Ahorro de batería",
            "Elige Sin restricciones y vuelve a Cuadre",
        )
        Brand.OTHER -> listOf(
            "Se abre la información de $appLabel",
            "Toca Batería",
            "Elige Sin restricciones (o No optimizar) y vuelve a Cuadre",
        )
    }

    /** The settings row the guide highlights for battery, per brand. */
    fun batteryRow(brand: Brand): String = if (brand == Brand.XIAOMI) "Ahorro de batería" else "Batería"

    val listenerSteps: List<String> = listOf(
        "Se abre Acceso a notificaciones",
        "Busca Cuadre y actívalo",
        "Toca Permitir y vuelve a Cuadre",
    )
}
