package eg.rafeeq.app

import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.tutorial.PermsGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The screen shows once and stays gone, which is what legacy's rfq_perms_done flag does. */
class PermsGateTest {

    @Test fun aFreshInstallShowsIt() {
        assertTrue(PermsGate.shouldShow(MemoryStore()))
    }

    @Test fun skippingOrFinishingHidesItForGood() {
        val store = MemoryStore()
        PermsGate.markDone(store)
        assertFalse(PermsGate.shouldShow(store))
        // and it survives a read of the same store, i.e. the next launch
        assertFalse(PermsGate.shouldShow(store))
    }

    @Test fun anotherValueDoesNotCountAsDone() {
        val store = MemoryStore()
        store.set(PermsGate.KEY, "0")
        assertTrue(PermsGate.shouldShow(store))
    }

    @Test fun theKeyIsLegacysOwn() {
        // App.jsx:1017 gates on rfq_perms_done; the port keeps the name so a migrated install does not see it twice
        org.junit.Assert.assertEquals("rfq_perms_done", PermsGate.KEY)
    }
}
