package eg.rafeeq.trains

import eg.rafeeq.app.core.SessionWipe
import eg.rafeeq.app.storage.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedTrainRoutesStoreTest {
    private class Store : KeyValueStore {
        private val values = LinkedHashMap<String, String>()
        override fun get(key: String): String? = values[key]
        override fun set(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun keys(): Set<String> = values.keys.toSet()
    }

    private val route = SavedRoute(
        requireNotNull(EnrStations.findById("606534187276566625")),
        requireNotNull(EnrStations.findById("606535384603557938")),
    )

    @Test fun recreatedRepositoryStoreCanRestoreSavedAndFollowedRoute() {
        val backing = Store()
        val first = SavedTrainRoutesStore(backing)
        first.add(route)
        first.add(route)
        first.setFollowed(route)

        val recreated = SavedTrainRoutesStore(backing)
        assertEquals(listOf(route), recreated.readSaved())
        assertEquals(route, recreated.readFollowed())
        assertEquals("606534187276566625|606535384603557938", backing.get(SavedTrainRoutesStore.SAVED_KEY))
        recreated.remove(route)
        recreated.setFollowed(null)
        assertTrue(first.readSaved().isEmpty())
        assertNull(first.readFollowed())
    }

    @Test fun invalidRowsDoNotBecomeTripsAndLogoutCannotLeaveStaleRoutes() {
        val backing = Store()
        backing.set(SavedTrainRoutesStore.SAVED_KEY, "bad|id\n606534187276566625|606534187276566625")
        val routes = SavedTrainRoutesStore(backing)
        assertTrue(routes.readSaved().isEmpty())
        routes.add(route)
        routes.setFollowed(route)
        SessionWipe.signOut(backing)
        // The same singleton store must see the removal rather than its old in-memory list.
        assertTrue(routes.readSaved().isEmpty())
        assertNull(routes.readFollowed())
    }
}
