package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The OSM terminal layer, against the same rules as the TfC one: a published point (never a guessed one), a
 * governorate that came from a reverse lookup, and no line count claimed where none is known.
 */
class GovernorateTerminalsOsmTest {

    private val root: JMap by lazy {
        val roots = listOf("src/main/assets/", "app/src/main/assets/")
        val file = roots.map { File(it + GovernorateTerminals.ASSET_OSM) }.firstOrNull { it.exists() }
            ?: error("missing bundled asset ${GovernorateTerminals.ASSET_OSM}")
        MiniJson.parse(file.bufferedReader(Charsets.UTF_8).use { it.readText() }) as? JMap
            ?: error("OSM terminals asset is not the document shape")
    }

    private val rows: List<JMap> by lazy { GovernorateTerminals.rows(root) }

    @Test fun everyOsmTerminalSurvivesTheRead() {
        val count = (T.jmap(root["meta"])["counts"] as? JMap)?.get("rows") as? Double
        assertEquals("the meta count must be the rows that survived the read", count?.toInt(), rows.size)
        assertTrue("the OSM layer carries rows", rows.size > 50)
    }

    @Test fun everyRowIsInsideEgyptAndNamed() {
        for (row in rows) {
            val lat = row["lat"] as? Double ?: error("row without lat: ${row["id"]}")
            val lng = row["lng"] as? Double ?: error("row without lng: ${row["id"]}")
            assertTrue("lat out of Egypt: ${row["id"]} $lat", lat in 22.0..31.7)
            assertTrue("lng out of Egypt: ${row["id"]} $lng", lng in 24.5..36.9)
            assertTrue("unnamed terminal: ${row["id"]}", T.strOr(row["hub"]).isNotBlank())
            assertTrue("no governorate: ${row["id"]}", T.strOr(row["governorate"]).isNotBlank())
        }
    }

    @Test fun everyRowCarriesItsProvenance() {
        for (row in rows) {
            assertTrue("no source: ${row["id"]}", T.strOr(row["source"]).startsWith("https://www.openstreetmap.org/"))
            assertTrue("no read date: ${row["id"]}", T.strOr(row["readAt"]).isNotEmpty())
            assertTrue("no document date: ${row["id"]}", T.strOr(row["sourceDocumentDate"]).isNotEmpty())
            assertTrue("no licence: ${row["id"]}", T.strOr(row["licence"]).contains("ODbL"))
            assertTrue("unknown join method: ${T.strOr(row["join"])}", T.strOr(row["join"]) in GovernorateTerminals.JOINS)
        }
    }

    @Test fun noRowClaimsLineCountsItDoesNotHave() {
        for (row in rows) {
            assertFalse("linesKnown must stay false: ${row["id"]}", row["linesKnown"] as? Boolean ?: true)
            assertTrue("lineIds must stay empty: ${row["id"]}", (row["lineIds"] as? List<*>)?.isEmpty() ?: true)
            assertTrue("no routes derived: ${row["id"]}", (row["routes"] as? List<*>)?.isEmpty() ?: true)
            assertTrue("no fare: ${row["id"]}", row["tariff"] == null)
        }
    }
}
