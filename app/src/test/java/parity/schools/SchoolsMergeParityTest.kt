package parity.schools

import eg.rafeeq.app.schools.SchoolsLogic
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Parity for SchoolsLogic.mergeDirectory against catalogBrowse.js:47-83.
 * Fixture: app/src/test/resources/schools/merge-cases.json (node native/parity/schools/gen.js).
 */
class SchoolsMergeParityTest {

    private fun fixture(): JSONObject {
        val stream = javaClass.classLoader.getResourceAsStream("schools/merge-cases.json")
            ?: error("schools/merge-cases.json missing from the test classpath")
        return JSONObject(stream.readBytes().decodeToString())
    }

    /** org.json → plain Kotlin values, so the port sees what the legacy code saw. */
    private fun plain(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> value.keys().asSequence().associateWith { plain(value.get(it)) }
        is JSONArray -> (0 until value.length()).map { plain(value.get(it)) }
        else -> value
    }

    private fun row(o: JSONObject): Map<String, Any?> = plain(o) as Map<String, Any?>

    /** Sorted key/value projection, so key order and absent-vs-undefined never decide a pass. */
    private fun canonical(row: Map<String, Any?>): List<String> =
        row.entries
            .filter { it.value != null }
            .sortedBy { it.key }
            .map { "${it.key}=${render(it.value)}" }

    private fun render(value: Any?): String = when (value) {
        is Map<*, *> -> value.entries.sortedBy { it.key.toString() }.joinToString(",", "{", "}") { "${it.key}:${render(it.value)}" }
        is List<*> -> value.joinToString(",", "[", "]") { render(it) }
        else -> value.toString()
    }

    @Test
    fun mergeMatchesLegacy() {
        val cases = fixture().getJSONArray("merges")
        assertEquals(5, cases.length())
        for (i in 0 until cases.length()) {
            val case = cases.getJSONObject(i)
            val name = case.getString("name")
            val catalogs = case.getJSONArray("catalogs")
            val input = (0 until catalogs.length()).map { c ->
                val catalog = catalogs.getJSONArray(c)
                (0 until catalog.length()).map { r -> row(catalog.getJSONObject(r)) }
            }
            val got = SchoolsLogic.mergeDirectory(input).map { canonical(it) }
            val expected = (0 until case.getJSONArray("rows").length()).map { r ->
                val pairs = case.getJSONArray("rows").getJSONArray(r)
                (0 until pairs.length()).map { p ->
                    val pair = pairs.getJSONArray(p)
                    "${pair.getString(0)}=${render(plain(pair.get(1)))}"
                }
            }
            assertEquals(name, expected, got)
        }
    }
}
