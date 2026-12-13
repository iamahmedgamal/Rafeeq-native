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
        // A stored order puts the tiles the person moved to the front and loses none of the rest. It used to be
        // written with «abroad», which left the home with its tile (12 Dec 2026) - a stored order that still names a
        // tile which no longer exists is the case worth protecting, so the order is written with two live ids and the
        // removed one is asserted gone rather than assumed gone.
        val ordered = ids(order = listOf("vault", "services", "abroad"))
        assertEquals(listOf("vault", "services"), ordered.take(2))
        assertTrue("a tile that left the home is not placed from a stored order", "abroad" !in ordered)
        assertTrue("every remaining tile is still there", ordered.containsAll(ids()))
    }
}
