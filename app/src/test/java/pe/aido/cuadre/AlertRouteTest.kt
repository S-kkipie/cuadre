package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Test
import pe.aido.cuadre.alerts.AlertRoute
import pe.aido.cuadre.alerts.of

class AlertRouteTest {
    @Test fun visibleDrivingFresh_isFullScreen() =
        assertEquals(AlertRoute.FULL_SCREEN, AlertRoute.of(uiVisible = true, drivingMode = true, fresh = true, overQuota = false))

    @Test fun visibleNotDrivingFresh_isNotification() =
        assertEquals(AlertRoute.NOTIFICATION, AlertRoute.of(uiVisible = true, drivingMode = false, fresh = true, overQuota = false))

    @Test fun hiddenDrivingFresh_isNotification() =
        assertEquals(AlertRoute.NOTIFICATION, AlertRoute.of(uiVisible = false, drivingMode = true, fresh = true, overQuota = false))

    @Test fun hiddenNotDrivingFresh_isNotification() =
        assertEquals(AlertRoute.NOTIFICATION, AlertRoute.of(uiVisible = false, drivingMode = false, fresh = true, overQuota = false))

    @Test fun staleIsSilentEvenWhenVisibleAndDriving() =
        assertEquals(AlertRoute.SILENT_NOTIFICATION, AlertRoute.of(uiVisible = true, drivingMode = true, fresh = false, overQuota = false))

    @Test fun staleIsSilentWhenHidden() =
        assertEquals(AlertRoute.SILENT_NOTIFICATION, AlertRoute.of(uiVisible = false, drivingMode = false, fresh = false, overQuota = false))

    @Test fun overQuotaIsSilentEvenWhenFreshVisibleAndDriving() =
        assertEquals(AlertRoute.SILENT_NOTIFICATION, AlertRoute.of(uiVisible = true, drivingMode = true, fresh = true, overQuota = true))

    @Test fun overQuotaIsSilentWhenHidden() =
        assertEquals(AlertRoute.SILENT_NOTIFICATION, AlertRoute.of(uiVisible = false, drivingMode = false, fresh = true, overQuota = true))
}
