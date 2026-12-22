package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pe.aido.cuadre.account.Entitlement
import pe.aido.cuadre.account.EntitlementState
import pe.aido.cuadre.account.EntitlementStorage
import pe.aido.cuadre.sync.CuadreApi
import pe.aido.cuadre.sync.SyncCodec

class EntitlementTest {
    private class FakeStorage(var saved: Entitlement? = null, var owner: String? = "ana@x.pe") : EntitlementStorage {
        override fun load(email: String?) = saved.takeIf { email != null && email == owner }
        override fun save(e: Entitlement, email: String) { saved = e; owner = email }
        override fun clear() { saved = null; owner = null }
    }

    private val ana = SyncCodec.Session("tok-ana", "Ana", "ana@x.pe")
    private val beto = SyncCodec.Session("tok-beto", "Beto", "beto@x.pe")

    private val now = 1_000_000L
    private val pro = Entitlement(now + 1, "play", false)

    @Test fun `isPro depends on until`() {
        assertTrue(Entitlement(now + 1, "trial", false).isPro(now))
        assertFalse(Entitlement(now, "trial", false).isPro(now))
        assertFalse(Entitlement(now - 1, "trial", false).isPro(now))
        assertFalse(Entitlement(null, null, true).isPro(now))
        assertFalse(Entitlement.FREE.isPro(now))
    }

    @Test fun `starts from the cache, or free`() {
        assertEquals(Entitlement.FREE, EntitlementState(FakeStorage(), ana.email).current.value)
        assertEquals(pro, EntitlementState(FakeStorage(pro), ana.email).current.value)
    }

    @Test fun `an answer is applied and cached`() {
        val storage = FakeStorage()
        val state = EntitlementState(storage, ana.email)
        state.apply(CuadreApi.Result.Ok(pro), ana, ana)
        assertEquals(pro, state.current.value)
        assertEquals(pro, storage.saved)
    }

    @Test fun `trial and verify answers keep the known playBilling`() {
        val storage = FakeStorage(Entitlement(null, null, true, playBilling = true))
        val state = EntitlementState(storage, ana.email)
        state.apply(CuadreApi.Result.Ok(pro), ana, ana, keepPlayBilling = true)
        assertEquals(pro.copy(playBilling = true), state.current.value)
        assertEquals(pro.copy(playBilling = true), storage.saved)
    }

    @Test fun `network errors and rejections keep the cache`() {
        val storage = FakeStorage(pro)
        val state = EntitlementState(storage, ana.email)
        state.apply(CuadreApi.Result.Failed("IO"), ana, ana)
        state.apply(CuadreApi.Result.Rejected(409), ana, ana)
        assertEquals(pro, state.current.value)
        assertEquals(pro, storage.saved)
    }

    @Test fun `reset goes back to free and clears the cache`() {
        val storage = FakeStorage(pro)
        val state = EntitlementState(storage, ana.email)
        state.reset()
        assertEquals(Entitlement.FREE, state.current.value)
        assertNull(storage.saved)
    }

    @Test fun `an answer for a session that is gone or changed is dropped`() {
        val storage = FakeStorage()
        val state = EntitlementState(storage, ana.email)
        state.apply(CuadreApi.Result.Ok(pro), ana, null) // signed out meanwhile
        state.apply(CuadreApi.Result.Ok(pro), ana, beto) // another account meanwhile
        assertEquals(Entitlement.FREE, state.current.value)
        assertNull(storage.saved)
    }

    @Test fun `a verify answer for the account that bought is dropped after switching to another`() {
        val storage = FakeStorage()
        val state = EntitlementState(storage, ana.email)
        // PlayBilling captured ana before verify; beto signed in while it ran.
        state.apply(CuadreApi.Result.Ok(pro), ana, beto, keepPlayBilling = true)
        assertEquals(Entitlement.FREE, state.current.value)
        assertNull(storage.saved)
    }

    @Test fun `a cache from another account is ignored`() {
        assertEquals(Entitlement.FREE, EntitlementState(FakeStorage(pro, "ana@x.pe"), beto.email).current.value)
        assertEquals(Entitlement.FREE, EntitlementState(FakeStorage(pro), null).current.value)
    }

    @Test fun `switching account loads that account's cache or free`() {
        val state = EntitlementState(FakeStorage(pro, "ana@x.pe"), ana.email)
        state.switchTo(beto.email)
        assertEquals(Entitlement.FREE, state.current.value)
        state.switchTo(ana.email)
        assertEquals(pro, state.current.value)
    }

    @Test fun `a 200 that is not JSON is a failure, not a crash`() {
        val server = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
        val body = "<html>Login to the wifi</html>"
        val t = Thread {
            server.accept().use { c ->
                c.getInputStream().read(ByteArray(4096))
                c.getOutputStream().write(
                    "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body".toByteArray(),
                )
            }
        }.also { it.start() }
        try {
            val r = CuadreApi("http://127.0.0.1:${server.localPort}").entitlement("tok")
            assertTrue(r.toString(), r is CuadreApi.Result.Failed)
        } finally {
            server.close()
            t.join(2000)
        }
    }
}
