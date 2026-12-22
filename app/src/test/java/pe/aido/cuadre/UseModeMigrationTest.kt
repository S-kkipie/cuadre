package pe.aido.cuadre

import org.junit.Assert.assertEquals
import org.junit.Test
import pe.aido.cuadre.data.UseMode
import pe.aido.cuadre.data.effective

/** Stores are hidden: whatever mode a phone saved, the app runs as a single phone. */
class UseModeMigrationTest {
    @Test fun ownerRunsAsLocal() = assertEquals(UseMode.LOCAL, UseMode.OWNER.effective())
    @Test fun workerRunsAsLocal() = assertEquals(UseMode.LOCAL, UseMode.WORKER.effective())
    @Test fun unsetRunsAsLocal() = assertEquals(UseMode.LOCAL, (null as UseMode?).effective())
}
