package eg.rafeeq.app.services

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * «تتعمل أونلاين» / «زيارة» — the badge is a claim about a real service, so the table behind it has to point at
 * services the app actually ships, and every row has to say where it was read (main, 19 Dec; review, 20 Dec).
 *
 * This is a data gate on the files the bundle ships, not on a fixture: a row for an id that is not in
 * `services.json` would print a badge nobody can open, and a row without a source or a read date is a claim with
 * nothing behind it.
 */
class ServiceOnlineDataTest {

    private fun asset(name: String): String {
        val roots = listOf("src/main/assets/data/", "app/src/main/assets/data/")
        val file = roots.map { java.io.File(it + name) }.firstOrNull { it.isFile }
        assertTrue("bundled $name not found", file != null)
        return file!!.readText()
    }

    @Test fun everyBadgePointsAtAServiceTheAppShips() {
        val serviceIds = mutableSetOf<String>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    node.optString("id").takeIf { it.isNotBlank() }?.let { serviceIds += it }
                    node.keys().forEach { walk(node.opt(it)) }
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
            }
        }
        walk(JSONObject(asset("services.json")))
        val rows = JSONArray(asset("services-online.json"))
        var withBadge = 0
        var unknown = 0
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val id = row.optString("service_id").trim()
            assertTrue("a row with no service_id", id.isNotEmpty())
            assertTrue("row $id points at a service the app does not ship", id in serviceIds)
            assertTrue("row $id has no source", row.optString("source").startsWith("https://"))
            assertTrue("row $id has no read date", row.optString("readAt").matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
            assertTrue("row $id has no reason", row.optString("why").trim().isNotEmpty())
            when (row.optString("status").trim()) {
                "online", "visit" -> withBadge++
                "unknown" -> unknown++
                else -> throw AssertionError("row $id has a status the badge cannot read: " + row.optString("status"))
            }
        }
        assertTrue("the table must carry some read services", withBadge > 0)
        // The state that draws nothing is a real state, not an accident: a table where every service was read
        // would leave the «no badge» path untested.
        assertTrue("no unknown row: the no-badge state is not exercised", unknown > 0)
    }

    @Test fun aServiceDoesNotGetTwoRows() {
        val rows = JSONArray(asset("services-online.json"))
        val ids = mutableSetOf<String>()
        for (i in 0 until rows.length()) ids += rows.getJSONObject(i).optString("service_id")
        assertEquals("a service must not get two rows", rows.length(), ids.size)
    }
}
