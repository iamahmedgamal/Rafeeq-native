package eg.rafeeq.app.datapacks

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A pack must never be able to empty a screen.
 *
 * Shot 45-lrt-tab on 56476504 (run 50536283102): the LRT calculator opened with no line chips and no
 * route because an installed transitData pack did not carry LRT_AND_MONORAIL and the loader read the
 * pack instead of the bundled copy. These tests pin the fix: the pack wins where it speaks, the bundle
 * covers what it dropped, and the dropped keys are named rather than swallowed.
 */
class DataPackMergeTest {

    private val bundled = """
        {"LRT_AND_MONORAIL":[{"id":"lrt"},{"id":"monorail_east"},{"id":"monorail_west"}],
         "METRO_LINES":{"line1":{},"line3":{}},"TRAIN_STATIONS":[{"name":"القاهرة"}]}
    """.trimIndent()

    @Test fun aPackThatDroppedAKeyCannotEmptyThatKey() {
        val installed = """{"METRO_LINES":{"line1":{},"line2":{}}}"""
        val merged = JSONObject(DataPacks.mergeInstalledText(bundled, installed, "transitData"))
        assertEquals("the pack must not be able to delete LRT_AND_MONORAIL", 3, merged.getJSONArray("LRT_AND_MONORAIL").length())
        assertNotNull(merged.optJSONArray("TRAIN_STATIONS"))
    }

    @Test fun thePackWinsWhereItSpeaks() {
        val installed = """{"METRO_LINES":{"line1":{},"line2":{},"line3":{}}}"""
        val merged = JSONObject(DataPacks.mergeInstalledText(bundled, installed, "transitData"))
        assertEquals("a key the pack carries is the pack's", 3, merged.getJSONObject("METRO_LINES").length())
    }

    @Test fun aPackWithAShorterObjectCannotDeleteTheRestOfIt() {
        // The deep case: the pack carries METRO_LINES, but only two of the three lines. A key-level merge
        // would replace the whole object and delete line3 - the same loss as dropping the key entirely.
        val installed = """{"METRO_LINES":{"line1":{},"line2":{}}}"""
        val merged = JSONObject(DataPacks.mergeInstalledText(bundled, installed, "transitData"))
        val lines = merged.getJSONObject("METRO_LINES")
        assertEquals("every line the bundle has must survive", 3, lines.length())
        assertTrue("line3 comes from the bundle", lines.has("line3"))
    }

    @Test fun anEmptyOrBrokenPackLeavesTheBundledCopyWhole() {
        for (installed in listOf(null, "", "   ", "not json")) {
            val merged = JSONObject(DataPacks.mergeInstalledText(bundled, installed, "transitData"))
            assertEquals(3, merged.getJSONArray("LRT_AND_MONORAIL").length())
            assertTrue(merged.has("TRAIN_STATIONS"))
        }
    }
}
