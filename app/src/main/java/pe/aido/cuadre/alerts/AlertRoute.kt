package pe.aido.cuadre.alerts

/** How a confirmed payment is announced: the big green screen, or a notification with sound. */
enum class AlertRoute {
    FULL_SCREEN,
    NOTIFICATION;

    companion object
}

/** The big screen only appears in driving mode with the app on screen; otherwise a notification. */
fun AlertRoute.Companion.of(uiVisible: Boolean, drivingMode: Boolean): AlertRoute =
    if (uiVisible && drivingMode) AlertRoute.FULL_SCREEN else AlertRoute.NOTIFICATION
