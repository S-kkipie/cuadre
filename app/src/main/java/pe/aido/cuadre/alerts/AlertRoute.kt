package pe.aido.cuadre.alerts

/**
 * How a confirmed payment is announced: the big green screen, a notification with sound, or a
 * silent notification for stale payments.
 */
enum class AlertRoute {
    FULL_SCREEN,
    NOTIFICATION,
    SILENT_NOTIFICATION;

    companion object
}

/**
 * The big screen only appears in driving mode with the app on screen, and only for a fresh
 * payment. A stale one (recovered late, e.g. from the shade) is recorded quietly: no screen, no sound.
 * Past the free daily quota ([overQuota]) it is recorded quietly too.
 */
fun AlertRoute.Companion.of(uiVisible: Boolean, drivingMode: Boolean, fresh: Boolean, overQuota: Boolean): AlertRoute = when {
    !fresh || overQuota -> AlertRoute.SILENT_NOTIFICATION
    uiVisible && drivingMode -> AlertRoute.FULL_SCREEN
    else -> AlertRoute.NOTIFICATION
}
