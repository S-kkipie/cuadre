package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Test
import pe.aido.cuadre.alerts.AlertRoute
import pe.aido.cuadre.alerts.of

class AlertRouteTest {
    @Test fun visibleDrivingFresh_isFullScreen() =
        assertEquals(AlertRoute.FULL_SCREEN, AlertRoute.of(uiVisible = true, drivingMode = true, fresh = true))

    @Test fun visibleNotDrivingFresh_isNotification() =
        assertEquals(AlertRoute.NOTIFICATION, AlertRoute.of(uiVisible = true, drivingMode = false, fresh = true))

    @Test fun hiddenDrivingFresh_isNotification() =
        assertEquals(AlertRoute.NOTIFICATION, AlertRoute.of(uiVisible = false, drivingMode = true, fresh = true))

    @Test fun hiddenNotDrivingFresh_isNotification() =
        assertEquals(AlertRoute.NOTIFICATION, AlertRoute.of(uiVisible = false, drivingMode = false, fresh = true))

    @Test fun staleIsSilentEvenWhenVisibleAndDriving() =
        assertEquals(AlertRoute.SILENT_NOTIFICATION, AlertRoute.of(uiVisible = true, drivingMode = true, fresh = false))

    @Test fun staleIsSilentWhenHidden() =
        assertEquals(AlertRoute.SILENT_NOTIFICATION, AlertRoute.of(uiVisible = false, drivingMode = false, fresh = false))
}
