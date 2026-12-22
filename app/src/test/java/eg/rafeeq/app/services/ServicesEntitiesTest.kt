package eg.rafeeq.app.services

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The services map is data, and this is the guard that keeps it bound to the catalogue.
 *
 * The counts are the map's own promise (51 entities: 41 single, 10 that open a page; 12 sections), and every
 * `service_id` it names must exist in `services.json` - the map may point at a service, it may never invent one.
 * A row that lost its service would be a card that opens nothing.
 */
class ServicesEntitiesTest {

    private fun asset(path: String): File {
        val roots = listOf("src/main/assets/$path", "app/src/main/assets/$path")
        return roots.map { File(it) }.firstOrNull { it.isFile }
            ?: error("asset not found in either module root: $roots")
    }

    private val entities: List<ServiceEntity> by lazy {
        ServicesEntities.parse(asset("data/services-entities-v3.json").readText())
    }

    private val catalogueIds: Set<String> by lazy {
        val root = JSONObject(asset("data/services.json").readText())
        // The catalogue keeps its rows under BUILTIN (ServiceCatalog.load reads the same key).
        val rows = root.optJSONArray("BUILTIN") ?: org.json.JSONArray()
        val ids = HashSet<String>()
        for (i in 0 until rows.length()) ids += rows.getJSONObject(i).optString("id")
        assertTrue("services.json parsed no rows", ids.isNotEmpty())
        ids
    }

    @Test fun theMapHasTheCountsItPromises() {
        // DIAGNOSTIC (main, 22 Dec): print which asset entry parse() drops, so the count mismatch is read from the
        // log instead of guessed. Temporary by design - it stays in the test, never in production code.
        run {
            val root = JSONObject(asset("data/services-entities-v3.json").readText())
            val raw = root.optJSONArray("entities") ?: org.json.JSONArray()
            val rawIds = (0 until raw.length()).map { raw.getJSONObject(it).optString("entity_id") }
            val parsedIds = entities.map { it.id }
            println("DIAG entities raw=${raw.length()} parsed=${entities.size}")
            println("DIAG dropped=" + rawIds.filterNot { it in parsedIds })
            println("DIAG rawIdsBlank=" + rawIds.count { it.isBlank() })
            println("DIAG parsedIds=" + parsedIds.joinToString(","))
        }
        assertEquals(51, entities.size)
        assertEquals(41, entities.count { !it.opens })
        assertEquals(10, entities.count { it.opens })
        assertEquals(12, entities.map { it.section }.distinct().size)
        assertEquals(entities.size, entities.map { it.id }.distinct().size)
    }

    @Test fun everyNamedServiceExistsInTheCatalogue() {
        val named = ArrayList<String>()
        for (e in entities) {
            e.cardOptions.forEach { named += it.serviceId }
            e.procedures.forEach { p -> named += p.serviceIds }
            e.secondaryButtons.forEach { named += it.serviceId }
        }
        assertTrue("the map names no services at all", named.isNotEmpty())
        assertTrue("blank service_id in the map", named.none { it.isBlank() })
        val missing = named.filter { it !in catalogueIds }.distinct()
        assertTrue("service_id not in the catalogue: $missing", missing.isEmpty())
    }

    @Test fun everyEntityOpensSomething() {
        val dead = entities.filter { it.firstServiceId.isNullOrBlank() }.map { it.id }
        assertTrue("entities with no first service: $dead", dead.isEmpty())
    }

    @Test fun theShapeFollowsTheOpensFlag() {
        for (e in entities) {
            if (e.opens) {
                assertTrue("${e.id} opens a page but has no procedures", e.procedures.isNotEmpty())
                assertTrue("${e.id} opens a page but carries card options", e.cardOptions.isEmpty())
            } else {
                assertTrue("${e.id} is a card but has no options", e.cardOptions.isNotEmpty())
            }
        }
    }

    @Test fun sectionsKeepTheUsageOrder() {
        val sections = ServicesEntities.sections(entities)
        assertEquals(12, sections.size)
        assertEquals("أوراقك الشخصية", sections.first().first)
        assertEquals("بطاقة الرقم القومي", sections.first().second.first().name)
    }
}
