package eg.rafeeq.app
import eg.rafeeq.app.storage.*
import org.junit.Assert.*
import org.junit.Test
class HomeOrderStoreTest {
    // Behaviour written from HomeHub.jsx:79-81 (not run against JS): non-array or bad JSON gives null, non-strings are dropped.
    @Test fun roundTripAndBadData() {
        val s = MemoryStore()
        assertNull(HomeOrderStore.load(s))
        HomeOrderStore.save(s, listOf("services", "worship")); assertEquals(listOf("services", "worship"), HomeOrderStore.load(s))
        assertEquals("[\"services\",\"worship\"]", s.get("rfq_home_order"))
        s.set("rfq_home_order", "[\"a\",1,null,\"b\"]"); assertEquals(listOf("a", "b"), HomeOrderStore.load(s))
        s.set("rfq_home_order", "{\"a\":1}"); assertNull(HomeOrderStore.load(s))
        s.set("rfq_home_order", "oops"); assertNull(HomeOrderStore.load(s))
        HomeOrderStore.save(s, null); assertNull(s.get("rfq_home_order"))
    }
}
