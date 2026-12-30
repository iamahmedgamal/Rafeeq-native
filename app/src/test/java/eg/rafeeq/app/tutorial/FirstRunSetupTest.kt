package eg.rafeeq.app.tutorial

import eg.rafeeq.app.storage.HomeOrderStore
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.worship.ui.WorshipCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirstRunSetupTest {
    @Test fun skippingWritesNothing() {
        val store = MemoryStore()
        FirstRunSetup.saveCity(store, gps = false, cityKey = null)
        FirstRunSetup.saveSections(store, emptyList(), listOf("a", "b"))
        assertNull(store.get(WorshipCache.CITY_MODE_KEY))
        assertNull(store.get(HomeOrderStore.KEY))
    }

    @Test fun aPickedGovernorateIsManualAndGpsIsAuto() {
        val store = MemoryStore()
        FirstRunSetup.saveCity(store, gps = false, cityKey = "Alexandria")
        assertEquals("manual", store.get(WorshipCache.CITY_MODE_KEY))
        assertEquals("Alexandria", store.get(WorshipCache.CITY_KEY))
        FirstRunSetup.saveCity(store, gps = true, cityKey = null)
        assertEquals("auto", store.get(WorshipCache.CITY_MODE_KEY))
    }

    @Test fun pickedSectionsLeadInPickOrder() {
        assertEquals(listOf("c", "a", "b", "d"), FirstRunSetup.orderFor(listOf("c", "a", "x"), listOf("a", "b", "c", "d")))
    }
}
