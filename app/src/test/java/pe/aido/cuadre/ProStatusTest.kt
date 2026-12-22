package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Test
import pe.aido.cuadre.account.Entitlement
import pe.aido.cuadre.account.ProStatus
import pe.aido.cuadre.sync.CuadreApi
import java.time.ZoneId
import java.time.ZonedDateTime

class ProStatusTest {
    private val lima = ZoneId.of("America/Lima")
    private val now = ZonedDateTime.of(2026, 12, 22, 10, 0, 0, 0, lima).toInstant().toEpochMilli()
    private val until = ZonedDateTime.of(2026, 12, 29, 10, 0, 0, 0, lima).toInstant().toEpochMilli()

    @Test fun proShowsTheEndDate() =
        assertEquals("Tienes Pro hasta el 29 de diciembre de 2026", ProStatus.label(Entitlement(until, "trial", false), now, lima))

    @Test fun freeShowsTheDailyLimit() =
        assertEquals("Plan gratis: 10 anuncios al día", ProStatus.label(Entitlement.FREE, now, lima))

    @Test fun expiredProIsFree() =
        assertEquals("Plan gratis: 10 anuncios al día", ProStatus.label(Entitlement(now - 1, "trial", false), now, lima))

    @Test fun endDateUsesTheLocalDayNotUtc() {
        val lateNight = ZonedDateTime.of(2026, 12, 29, 23, 30, 0, 0, lima).toInstant().toEpochMilli() // already the 30th in UTC
        assertEquals("Tienes Pro hasta el 29 de diciembre de 2026", ProStatus.label(Entitlement(lateNight, "trial", false), now, lima))
    }

    @Test fun trialSuccessSaysUntilWhen() =
        assertEquals(
            "Listo: tienes Pro hasta el 29 de diciembre de 2026",
            ProStatus.trialMessage(CuadreApi.Result.Ok(Entitlement(until, "trial", false)), lima).text,
        )

    @Test fun trialAlreadyUsed() =
        assertEquals("Ya usaste tu prueba gratis", ProStatus.trialMessage(CuadreApi.Result.Rejected(409), lima).text)

    @Test fun trialExpiredSession() =
        assertEquals("Tu sesión venció. Entra otra vez.", ProStatus.trialMessage(CuadreApi.Result.Rejected(401), lima).text)

    @Test fun trialOtherRejection() =
        assertEquals("No se pudo activar la prueba. Inténtalo otra vez.", ProStatus.trialMessage(CuadreApi.Result.Rejected(500), lima).text)

    @Test fun trialOffline() =
        assertEquals("Sin conexión. Revisa tu internet e inténtalo otra vez.", ProStatus.trialMessage(CuadreApi.Result.Failed("x"), lima).text)


    @Test fun onlyTrialSuccessIsSuccess() {
        org.junit.Assert.assertTrue(ProStatus.trialMessage(CuadreApi.Result.Ok(Entitlement(until, "trial", false)), lima).success)
        org.junit.Assert.assertFalse(ProStatus.trialMessage(CuadreApi.Result.Rejected(409), lima).success)
    }

    @Test fun trial401AsksForLogin() =
        org.junit.Assert.assertTrue(ProStatus.needsLogin(CuadreApi.Result.Rejected(401)))
}
