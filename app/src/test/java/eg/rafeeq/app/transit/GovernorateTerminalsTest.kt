package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The governorate terminals asset, against the rules it was built under: a published coordinate (never a guessed
 * one), a line count only where a published feed could be joined to it, and no fare anywhere.
 */
class GovernorateTerminalsTest {

    private fun asset(): File {
        val roots = listOf("src/main/assets/", "app/src/main/assets/")
        return roots.map { File(it + GovernorateTerminals.ASSET) }.firstOrNull { it.exists() }
            ?: error("missing bundled asset ${GovernorateTerminals.ASSET}")
    }

    private val root: JMap by lazy {
        MiniJson.parse(asset().bufferedReader(Charsets.UTF_8).use { it.readText() }) as? JMap
            ?: error("terminals asset is not the document shape")
    }

    private val rows: List<JMap> by lazy { GovernorateTerminals.rows(root) }

    @Test fun everyPublishedTerminalIsARow() {
        val declared = T.jmap(root["meta"])["counts"] as? JMap
        val count = (declared?.get("terminals") as? Double)?.toInt()
        assertEquals("the meta count must be the rows that survived the read", count, rows.size)
        assertTrue("the two published layers carry 338 terminals", rows.size == 338)
    }

    @Test fun everyRowIsInsideEgyptAndNamed() {
        for (row in rows) {
            val lat = row["lat"] as? Double ?: error("row without lat: ${row["id"]}")
            val lng = row["lng"] as? Double ?: error("row without lng: ${row["id"]}")
            assertTrue("lat out of Egypt: ${row["id"]} $lat", lat in 22.0..31.7)
            assertTrue("lng out of Egypt: ${row["id"]} $lng", lng in 24.5..36.9)
            assertTrue("unnamed terminal: ${row["id"]}", T.strOr(row["hub"]).isNotBlank())
            // The coarse «القاهرة الكبرى» city was the defect the 21 Dec read fixed: 280 rows carried the label
            // whatever their coordinates said, so a Qalyubia stop read as Cairo. Every row now names the city its
            // coordinates fall in (governorateSource records the reverse geocode), so the guard is the opposite of
            // what it was — a row that still says «القاهرة الكبرى» is the regression, not the requirement.
            assertTrue(
                "city must be the row's own city, not the coarse Cairo label: ${row["id"]}",
                T.strOr(row["city"]).isNotBlank() && T.strOr(row["city"]) != "القاهرة الكبرى",
            )
            assertTrue("governorate must be named: ${row["id"]}", T.strOr(row["governorate"]).isNotBlank())
        }
    }

    @Test fun everyRowCarriesItsProvenance() {
        for (row in rows) {
            assertTrue("no source: ${row["id"]}", T.strOr(row["source"]).startsWith("https://"))
            assertTrue("no read date: ${row["id"]}", T.strOr(row["readAt"]).isNotEmpty())
            assertTrue("no document date: ${row["id"]}", T.strOr(row["sourceDocumentDate"]).isNotEmpty())
            val join = T.strOr(row["join"])
            assertTrue("unknown join method: $join", join in GovernorateTerminals.JOINS)
        }
    }

    @Test fun aNameJoinSaysWhichPublishedNameMatched() {
        for (row in rows) {
            val join = T.strOr(row["join"])
            val lang = T.strOr(row["nameLang"])
            assertTrue("unknown name language: $lang", lang in setOf("", "en", "ar"))
            if (join == "name" || join == "name_union") {
                assertTrue("a name join must say which published name matched: ${row["id"]}", lang.isNotEmpty())
            } else {
                assertEquals("only a name join carries a name language: ${row["id"]}", "", lang)
            }
        }
    }

    @Test fun aRowWithoutAJoinHasNoLineCount() {
        val unjoined = rows.filter { T.strOr(it["join"]).isEmpty() }
        assertTrue("the layers keep terminals the feed cannot place", unjoined.isNotEmpty())
        for (row in unjoined) {
            assertTrue("no invented lines: ${row["id"]}", (row["routes"] as List<*>).isEmpty())
            assertEquals(0, (row["stops"] as? Double)?.toInt())
        }
    }

    @Test fun aMergedCountSaysHowManyStopsItMerged() {
        for (row in rows) {
            val join = T.strOr(row["join"])
            val stops = (row["stops"] as? Double)?.toInt() ?: 0
            when (join) {
                "name", "geo150" -> {
                    assertEquals("a single join is one stop: ${row["id"]}", 1, stops)
                    assertTrue("a joined row has lines: ${row["id"]}", (row["routes"] as List<*>).isNotEmpty())
                }
                "name_union", "geo_union" -> {
                    assertTrue("a union merges at least two stops: ${row["id"]}", stops >= 2)
                    assertTrue("a unioned row has lines: ${row["id"]}", (row["routes"] as List<*>).isNotEmpty())
                    assertTrue(
                        "a merged count must say so on the row: ${row["id"]}",
                        T.strOr(row["note"]).contains("$stops"),
                    )
                }
                else -> Unit
            }
        }
    }

    @Test fun everyLineNameResolves() {
        val lineNames = T.jmap(root["lines"])
        assertTrue("the asset carries its line names once", lineNames.isNotEmpty())
        for (row in rows) {
            for (name in (row["routes"] as List<*>).filterIsInstance<String>()) {
                assertTrue("empty line name on ${row["id"]}", name.isNotBlank())
                assertFalse("raw route id leaked onto a card: $name", name.startsWith("P_") || name.startsWith("p3-"))
            }
        }
    }

    @Test fun noRowCarriesAFare() {
        for (row in rows) {
            assertFalse("a fare the source does not publish: ${row["id"]}", row.containsKey("fare"))
            val tariff = row["tariff"] as? JMap ?: error("no tariff state: ${row["id"]}")
            assertEquals("no-numbers", T.strOr(tariff["state"]))
            assertTrue("a tariff without its page: ${row["id"]}", T.strOr(tariff["pageUrl"]).startsWith("http"))
            assertFalse("a tariff amount the page does not print: ${row["id"]}", tariff.containsKey("amount"))
        }
    }
}
