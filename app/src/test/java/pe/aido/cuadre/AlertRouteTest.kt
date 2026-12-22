package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Test
import pe.aido.cuadre.alerts.AlertRoute
import pe.aido.cuadre.alerts.of

class AlertRouteTest {
    @Test fun visibleAndDriving_isFullScreen() =
        assertEquals(AlertRoute.FULL_SCREEN, AlertRoute.of(uiVisible = true, drivingMode = true))

    @Test fun visibleNotDriving_isNotification() =
        assertEquals(AlertRoute.NOTIFICATION, AlertRoute.of(uiVisible = true, drivingMode = false))

    @Test fun hiddenDriving_isNotification() =
        assertEquals(AlertRoute.NOTIFICATION, AlertRoute.of(uiVisible = false, drivingMode = true))

    @Test fun hiddenNotDriving_isNotification() =
        assertEquals(AlertRoute.NOTIFICATION, AlertRoute.of(uiVisible = false, drivingMode = false))
}
