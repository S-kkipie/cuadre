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

class EntitlementTest {
    private class FakeStorage(var saved: Entitlement? = null) : EntitlementStorage {
        override fun load() = saved
        override fun save(e: Entitlement) { saved = e }
        override fun clear() { saved = null }
    }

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
        assertEquals(Entitlement.FREE, EntitlementState(FakeStorage()).current.value)
        assertEquals(pro, EntitlementState(FakeStorage(pro)).current.value)
    }

    @Test fun `an answer is applied and cached`() {
        val storage = FakeStorage()
        val state = EntitlementState(storage)
        state.apply(CuadreApi.Result.Ok(pro))
        assertEquals(pro, state.current.value)
        assertEquals(pro, storage.saved)
    }

    @Test fun `network errors and rejections keep the cache`() {
        val storage = FakeStorage(pro)
        val state = EntitlementState(storage)
        state.apply(CuadreApi.Result.Failed("IO"))
        state.apply(CuadreApi.Result.Rejected(409))
        assertEquals(pro, state.current.value)
        assertEquals(pro, storage.saved)
    }

    @Test fun `reset goes back to free and clears the cache`() {
        val storage = FakeStorage(pro)
        val state = EntitlementState(storage)
        state.reset()
        assertEquals(Entitlement.FREE, state.current.value)
        assertNull(storage.saved)
    }
}
