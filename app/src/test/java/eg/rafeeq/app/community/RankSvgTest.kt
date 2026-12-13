package eg.rafeeq.app.community

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The five insignia the app actually draws.
 *
 * This test used to assert shape counts against `src/main/res/raw/community_rank_*.svg` - the legacy web artwork,
 * which nothing in the app renders. The set a phone draws is the XML vector drawables in `res/drawable`, so the old
 * test would pass happily while a wrong or truncated insignia shipped. It now reads the drawables themselves, and
 * keeps the legacy SVGs covered separately as the parity fixtures they are.
 */
class RankSvgTest {

    private val ids = listOf("new", "active", "guide", "expert", "ambassador")
    private fun drawable(id: String) = File("src/main/res/drawable/community_rank_$id.xml")
    private fun fixture(id: String) = File("src/main/res/raw/community_rank_$id.svg")

    private val path = Regex("<path\\b[^>]*/>")
    private val attr = Regex("([a-zA-Z:-]+)=\"([^\"]*)\"")

    private fun paths(id: String): List<Map<String, String>> =
        path.findAll(drawable(id).readText()).map { m ->
            attr.findAll(m.value).associate { it.groupValues[1] to it.groupValues[2] }
        }.toList()

    @Test fun everyRankHasADrawableWithArtInIt() {
        for (id in ids) {
            assertTrue("$id: no drawable at ${drawable(id).path}", drawable(id).isFile)
            assertTrue("$id: the drawable has no path in it", paths(id).isNotEmpty())
        }
    }

    @Test fun everyDrawableIsOnTheSameGrid() {
        for (id in ids) {
            val text = drawable(id).readText()
            assertTrue("$id: not a 24-unit grid", text.contains("android:viewportWidth=\"24\"") && text.contains("android:viewportHeight=\"24\""))
        }
    }

    @Test fun theSetIsOneInkAtOneWeight() {
        for (id in ids) {
            for (a in paths(id)) {
                assertEquals("$id: stroke colour", "#FF000000", a["android:strokeColor"])
                assertEquals("$id: stroke width", "2", a["android:strokeWidth"])
                assertEquals("$id: line cap", "round", a["android:strokeLineCap"])
                assertEquals("$id: line join", "round", a["android:strokeLineJoin"])
                assertTrue("$id: a filled shape is a second ink", !a.containsKey("android:fillColor"))
            }
        }
    }

    /** The number of paths each mark is drawn with: a swapped, emptied or doubled file shows up here. */
    @Test fun eachMarkKeepsItsOwnShape() {
        val expected = mapOf("new" to 1, "active" to 1, "guide" to 1, "expert" to 1, "ambassador" to 2)
        for ((id, n) in expected) assertEquals(id, n, paths(id).size)
    }

    /** The legacy SVGs are parity material for the web app, not the art the phone draws. They still parse. */
    @Test fun legacySvgFixturesStillParse() {
        val counts = mapOf("new" to 4, "active" to 4, "guide" to 8, "expert" to 14, "ambassador" to 21)
        for ((id, n) in counts) {
            assertTrue("$id: fixture missing", fixture(id).isFile)
            assertEquals(id, n, RankSvg.parse(fixture(id).readText()).size)
        }
    }

    @Test fun unknownRankFallsBackToNew() {
        assertEquals("new", RankVisuals.key("pro"))
        assertEquals("عضو جديد", RankVisuals.label(null))
        assertEquals(listOf(0, 25, 75, 200, 500), RankVisuals.ALL.map { it.third })
    }
}
