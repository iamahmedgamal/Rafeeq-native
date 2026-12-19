package eg.rafeeq.app.config

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteConfigTest {

    @Test fun bundledDefaultsAreCurrentBehaviour() {
        val cfg = RemoteConfig.BUNDLED
        assertTrue(cfg.disabledIds(healthFeatures = true).isEmpty())
        assertEquals(15, cfg.points.bestAnswer)
        assertTrue(cfg.visibleCatalog().isEmpty())
    }

    /**
     * The section states are the live-control states, not a second copy of them: a dashboard value the
     * live-control reader accepts must not be dropped by the config reader, and a typo must not slip through
     * one of the two. Pins both directions against the shared list.
     */
    @Test fun sectionStatesAreTheSharedLiveStates() {
        for (state in LIVE_STATES) {
            val cfg = remoteConfig(JSONObject("""{"schemaVersion":1,"sections":{"transit":{"state":"$state"}}}"""))
            assertEquals(state, cfg!!.section("transit").state)
        }
        assertNull(remoteConfig(JSONObject("""{"schemaVersion":1,"sections":{"transit":{"state":"paused"}}}""")))
    }

    @Test fun disabledSectionGatesAndAlwaysVisibleSurvives() {
        val cfg = remoteConfig(JSONObject(
            """{"schemaVersion":1,"sections":{
                 "transit":{"enabled":false},
                 "worship":{"enabled":false},
                 "home":{"state":"hidden"},
                 "goals":{"state":"maintenance","maintenance":"بنظبطها"}}}"""
        ))!!
        assertFalse(cfg.isEnabled("transit"))
        assertTrue(cfg.isEnabled("worship")) // legacy always-visible
        assertTrue(cfg.isEnabled("home")) // never trap the user
        assertFalse(cfg.isEnabled("goals")) // maintenance is unreachable
        assertEquals("بنظبطها", cfg.section("goals").maintenance)
    }

    /** Family is removed from both builds; a published family toggle is dropped. */
    @Test fun theFamilySectionIsAbsentWhateverBuildAsks() {
        val cfg = remoteConfig(JSONObject(
            """{"schemaVersion":1,"sections":{"family":{"enabled":true}}}"""
        ))!!
        assertFalse(cfg.isEnabled("family", healthFeatures = true))
        assertFalse(cfg.isEnabled("family", healthFeatures = false))
        assertFalse("family" in cfg.sections)
    }

    @Test fun invalidPackRejectedWhole() {
        assertNull(remoteConfig(null))
        assertNull(remoteConfig(JSONObject("""{"schemaVersion":2}""")))
        assertNull(remoteConfig(JSONObject(
            """{"schemaVersion":1,"points":{"bestAnswer":-5}}""")))
        assertNull(remoteConfig(JSONObject(
            """{"schemaVersion":1,"catalog":[{"id":"a","cost":-1,"days":30}]}""")))
        assertNull(remoteConfig(JSONObject(
            """{"schemaVersion":1,"catalog":[{"id":"a","cost":10,"days":30},{"id":"a","cost":5,"days":7}]}""")))
    }

    /** Item 21: the dashboard's home-card order rides the pack's `cards` array. */
    @Test fun dashboardCardOrderReadFromPack() {
        val cfg = remoteConfig(JSONObject(
            """{"schemaVersion":1,"cards":[{"id":"vault"},{"id":"goals"},{"id":"nope"}]}"""
        ))!!
        assertEquals(listOf("vault", "goals"), cfg.live!!.cards.map { it.id })
        // No cards published = no dashboard order, bundled behaviour stands.
        assertNull(remoteConfig(JSONObject("""{"schemaVersion":1}"""))!!.live)
        assertNull(RemoteConfig.BUNDLED.live)
    }

    @Test fun unknownSectionsDroppedPointsAndCatalogRead() {
        val cfg = remoteConfig(JSONObject(
            """{"schemaVersion":1,
                "sections":{"nope":{"enabled":false},"abroad":{"title":"سفر"}},
                "points":{"bestAnswer":20},
                "catalog":[{"id":"frame_gold","kind":"frame","target":"gold",
                            "title":"إطار ذهبي","days":90,"cost":120,"minXp":0},
                           {"id":"hidden_one","kind":"theme","target":"x",
                            "title":"مخفي","days":30,"cost":25,"visible":false}]}"""
        ))!!
        assertTrue(cfg.isEnabled("abroad"))
        assertEquals("سفر", cfg.labels()["abroad"])
        assertEquals(20, cfg.points.bestAnswer)
        assertEquals(10, cfg.points.usefulPost) // untouched field keeps bundled default
        assertEquals(listOf("frame_gold"), cfg.visibleCatalog().map { it.id })
    }
}
