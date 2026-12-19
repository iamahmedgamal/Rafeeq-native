package eg.rafeeq.app.transit

import org.json.JSONObject
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The LRT calculator's two defaults must always produce a route and a fare.
 *
 * Shot 45-lrt-tab on 56476504 (run 50536283102) opened with no line chips and no result: an installed
 * transitData pack had dropped LRT_AND_MONORAIL and the loader read the pack instead of the bundled
 * copy. The merge fix keeps the key, and this test pins the thing a person actually does on that
 * screen - the pair the screen starts with, solved against the real bundled data.
 */
class LrtCalculatorDataTest {

    private fun bundled(): JSONObject = JSONObject(
        File("src/main/res/raw/transit_data.json").readText(Charsets.UTF_8),
    )

    @Test fun theBundledDataStillCarriesTheThreeNetworks() {
        val nets = bundled().getJSONArray("LRT_AND_MONORAIL")
        assertTrue("the bundled copy must keep at least the three networks", nets.length() >= 3)
        val ids = (0 until nets.length()).map { nets.getJSONObject(it).optString("id") }
        assertTrue(ids.containsAll(listOf("lrt", "monorail_east", "monorail_west")))
    }

    @Test fun aThinPackStillSolvesTheCalculatorsDefaultPair() {
        // Exactly what a pack published before LRT_AND_MONORAIL existed looks like.
        val merged = eg.rafeeq.app.datapacks.DataPacks.mergeInstalledText(
            bundled().toString(), """{"METRO_LINES":{},"TRAIN_STATIONS":[]}""", "transitData",
        )
        val data = TransitData(eg.rafeeq.app.transit.T.jmap(eg.rafeeq.app.transit.MiniJson.parse(merged)))
        val route = data.solveLrtOrMonorailRoute("lrt", "عدلي منصور", "مدينة الفنون والثقافة")
        assertNotNull("the screen's own defaults must solve, not just any pair", route)
        assertTrue("a solved route must say how many stations", (route?.count ?: 0) > 1)
        assertNotNull("and it must carry a fare for the ticket line", route?.fare)
    }
}
