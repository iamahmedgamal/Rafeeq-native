package eg.rafeeq.app
import eg.rafeeq.app.ui.home.HomeModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dashboard order reaches the home (39-issue report, item 21): HomeRoute
 * passes live = remote.live, so a dashboard reorder applies through
 * applyLiveCards(). This reverses the earlier "dashboard must not reorder"
 * stance recorded here — that stance is exactly why the order never arrived.
 * The user's own saved order still wins over the dashboard's; with neither,
 * DEFAULT_ORDER stands.
 */
class HomeModelTest {
    private fun ids(labels: Map<String, String> = emptyMap(), disabled: Set<String> = emptySet(), order: List<String>? = null) =
        HomeModel.groups(true, null, labels, disabled, order).first().cards.map { it.id }

    @Test fun orderSameWithAndWithoutConfig() {
        val plain = ids()
        val labelled = ids(labels = mapOf("services" to "ورقك الجديد"))
        assertEquals(plain, labelled)
        // SPEC CHANGED, 19 Dec, by a written decision (Ahmed's own order, 27 Nov): «الطوارئ» is LAST, not first. A
        // grid that opens on emergencies tells every person the app is about emergencies; the sections people come
        // for lead, and the emergency door stays reachable at the end. emergencyIsTheLastTile pins that.
        assertEquals("emergency", plain.last())
        assertEquals(listOf("offices", "goals", "emergency"), plain.filter { it in setOf("offices", "goals", "emergency") })
    }

    @Test fun configChangesLabelsAndDisabledOnly() {
        val cards = HomeModel.groups(true, null, mapOf("services" to "  ورقك الجديد  "), setOf("schools"), null).first().cards
        assertEquals("ورقك الجديد", cards.first { it.id == "services" }.title)
        assertFalse(cards.any { it.id == "schools" })
        assertEquals(ids().filter { it != "schools" }, cards.map { it.id })
    }

    @Test fun dashboardOrderAppliesAndUserOrderWins() {
        val live = eg.rafeeq.app.config.liveConfiguration(org.json.JSONObject(
            """{"schemaVersion":1,"cards":[{"id":"vault"},{"id":"goals"}]}"""
        ))
        val dashboard = HomeModel.groups(true, live, emptyMap(), emptySet(), null).first().cards.map { it.id }
        // Named cards first in dashboard order; the rest keep DEFAULT_ORDER, none lost.
        assertEquals(listOf("vault", "goals"), dashboard.take(2))
        assertEquals(ids().filter { it !in setOf("vault", "goals") }, dashboard.drop(2))
        // The person's own saved order beats the dashboard's.
        val mine = HomeModel.groups(true, live, emptyMap(), emptySet(), listOf("schools")).first().cards.map { it.id }
        assertEquals("schools", mine.first())
        assertTrue(mine.containsAll(ids()))
    }

    @Test fun userOrderRespected() {
        // A stored order puts the tiles the person moved to the front and loses none of the rest. A stored order that
        // still names a tile which no longer exists is the case worth protecting, so the order carries a live pair
        // plus an id no build has ever had, and that id is asserted gone rather than assumed gone.
        // SPEC CHANGED, 19 Dec, by a written decision (main): «سفر وفلوس» is a live tile again — the documented
        // country table behind it arrived (20 countries, ISO 4217 + CLDR), so the card returns to the home screen.
        val ordered = ids(order = listOf("vault", "services", "a-tile-no-build-has"))
        assertEquals(listOf("vault", "services"), ordered.take(2))
        assertTrue("an unknown id is not placed from a stored order", "a-tile-no-build-has" !in ordered)
        assertTrue("every remaining tile is still there", ordered.containsAll(ids()))
        assertTrue("سفر وفلوس is back on the home", "abroad" in ids())
    }

    /**
     * The emergency tile is LAST (Ahmed's order, 27 Nov). It led the grid for a while because the code said so, and a
     * grid that opens on «الطوارئ» tells every person the app is about emergencies. The important sections come first
     * and the emergency door stays reachable at the end.
     */
    @Test fun emergencyIsTheLastTile() {
        val ordered = ids()
        assertEquals("emergency", ordered.last())
    }
}
