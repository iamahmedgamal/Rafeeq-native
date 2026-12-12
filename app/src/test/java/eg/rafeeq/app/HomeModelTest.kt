package eg.rafeeq.app
import eg.rafeeq.app.ui.home.HomeModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Intentional: dashboard publishing must not reorder a user's home
 * without them asking — the fix the web already made. Production
 * (HomeRoute) calls groups() without live=, so config affects
 * labels and disabled sections only, never order. Order is the
 * user's saved order, else DEFAULT_ORDER. One expectation, no
 * fixture edited in two directions.
 */
class HomeModelTest {
    private fun ids(labels: Map<String, String> = emptyMap(), disabled: Set<String> = emptySet(), order: List<String>? = null) =
        HomeModel.groups(true, null, labels, disabled, order).first().cards.map { it.id }

    @Test fun orderSameWithAndWithoutConfig() {
        val plain = ids()
        val labelled = ids(labels = mapOf("services" to "ورقك الجديد"))
        assertEquals(plain, labelled)
        // The emergency tile left the home with the card it opened (12 Dec 2026): its id is in neither the
        // order nor the grid, so a stored order that still names it simply finds nothing to place.
        assertFalse("emergency" in plain)
        assertEquals(listOf("offices", "goals"), plain.filter { it in setOf("offices", "goals", "emergency") })
    }

    @Test fun configChangesLabelsAndDisabledOnly() {
        val cards = HomeModel.groups(true, null, mapOf("services" to "  ورقك الجديد  "), setOf("schools"), null).first().cards
        assertEquals("ورقك الجديد", cards.first { it.id == "services" }.title)
        assertFalse(cards.any { it.id == "schools" })
        assertEquals(ids().filter { it != "schools" }, cards.map { it.id })
    }

    @Test fun userOrderRespected() {
        val ordered = ids(order = listOf("abroad", "vault"))
        assertEquals(listOf("abroad", "vault"), ordered.take(2))
        assertTrue(ordered.containsAll(ids()))
    }
}
