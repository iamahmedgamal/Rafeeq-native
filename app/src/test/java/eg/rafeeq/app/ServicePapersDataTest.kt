package eg.rafeeq.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * «الورقة ≠ الشرط» (main/Ahmed, 23 Dec): a paper is the document a person submits, a condition is a clause that
 * decides whether it applies. The catalogue used to keep both in one `docs` list, so «بطاقة 15 سنة وأكثر» showed
 * twelve entries most of which nobody can prepare, and a paper could open on an empty page.
 *
 * This walks the shipped catalogue rather than one screen: every service, every paper, every condition. It is the
 * guard that keeps a future data drop from putting a condition back into the papers list, or a paper in with no
 * detail for its page to show.
 */
class ServicePapersDataTest {

    private fun builtin(): JSONArray {
        val roots = listOf("src/main/assets/data/services.json", "app/src/main/assets/data/services.json")
        val f = roots.map { File(it) }.firstOrNull { it.isFile } ?: error("services asset not found")
        return JSONObject(f.readText()).getJSONArray("BUILTIN")
    }

    private fun names(a: JSONArray?): List<String> = buildList {
        if (a == null) return@buildList
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            o.optString("name").takeIf { it.isNotBlank() }?.let { add(it) }
        }
    }

    @Test
    fun `the papers list holds the paper names and nothing else`() {
        val rows = builtin()
        var papers = 0
        for (i in 0 until rows.length()) {
            val s = rows.getJSONObject(i)
            val docs = s.optJSONArray("docs") ?: JSONArray()
            val paperNames = names(s.optJSONArray("papers"))
            papers += paperNames.size
            if (paperNames.isNotEmpty()) {
                assertEquals("${s.getString("id")}: docs must be the paper names, in the same order",
                    paperNames, buildList { for (j in 0 until docs.length()) add(docs.getString(j)) })
            }
            // A condition is a sentence, not a document: the papers list may not carry one.
            for (j in 0 until docs.length()) {
                val d = docs.getString(j)
                assertTrue("${s.getString("id")}: a condition is sitting in the papers list -> $d",
                    !d.startsWith("لو ") && !d.contains("لو بتشتغل") && !d.contains("لو بتغيّر") && !d.contains("لو طالب"))
            }
        }
        assertTrue("expected the reviewed catalogue", papers > 200)
    }

    @Test
    fun `every paper carries something for its page to show`() {
        val rows = builtin()
        var checked = 0
        for (i in 0 until rows.length()) {
            val s = rows.getJSONObject(i)
            val ps = s.optJSONArray("papers") ?: continue
            for (j in 0 until ps.length()) {
                val p = ps.getJSONObject(j)
                val name = p.optString("name")
                assertTrue("${s.getString("id")}: a paper with no name", name.isNotBlank())
                val detail = listOf("what", "from", "how", "fee").any { p.optString(it).isNotBlank() }
                assertTrue("${s.getString("id")} / $name: a paper that would open on nothing", detail)
                checked++
            }
        }
        assertTrue("expected every paper to be checked", checked > 200)
    }

    @Test
    fun `a service with no papers says why`() {
        val rows = builtin()
        for (i in 0 until rows.length()) {
            val s = rows.getJSONObject(i)
            val docs = s.optJSONArray("docs") ?: JSONArray()
            if (docs.length() == 0) {
                assertTrue("${s.getString("id")}: no papers and no reason", s.optString("noDocs").isNotBlank())
            }
        }
    }

    @Test
    fun `a fee row with no price still says it is not published`() {
        val rows = builtin()
        var unpriced = 0
        for (i in 0 until rows.length()) {
            val s = rows.getJSONObject(i)
            val fees = s.optJSONArray("fees") ?: continue
            for (j in 0 until fees.length()) {
                val f = fees.getJSONObject(j)
                if (f.optString("price").isBlank() || f.isNull("price")) {
                    unpriced++
                    assertTrue("${s.getString("id")}: a fee row with no price and no state",
                        f.optString("state").isNotBlank())
                }
            }
        }
        assertTrue("expected the not-published rows the reviewed catalogue keeps", unpriced > 20)
    }

    @Test
    fun `every condition is a sentence with a kind`() {
        val rows = builtin()
        var conditions = 0
        for (i in 0 until rows.length()) {
            val s = rows.getJSONObject(i)
            val cs = s.optJSONArray("conditions") ?: continue
            for (j in 0 until cs.length()) {
                val c = cs.getJSONObject(j)
                assertTrue("${s.getString("id")}: a condition with no text", c.optString("text").isNotBlank())
                assertTrue("${s.getString("id")}: a condition with no kind", c.optString("kind").isNotBlank())
                conditions++
            }
        }
        assertTrue("expected the conditions separated out of docs", conditions > 150)
    }
}

/**
 * The reviewed catalogue (services-papers-v1.json) is the source the screens will read. These tests walk every case
 * of it, because the defect Ahmed found was one case in one service opening on nothing - a spot check would not have
 * caught it either.
 */
class ServicePapersV1DataTest {

    private fun root(): JSONObject {
        val roots = listOf("src/main/assets/data/services-papers-v1.json", "app/src/main/assets/data/services-papers-v1.json")
        val f = roots.map { File(it) }.firstOrNull { it.isFile } ?: error("papers catalogue not found")
        return JSONObject(f.readText())
    }

    private fun cases(root: JSONObject): List<Pair<JSONObject, JSONObject>> = buildList {
        val services = root.getJSONArray("services")
        for (i in 0 until services.length()) {
            val s = services.getJSONObject(i)
            val cs = s.optJSONArray("cases") ?: continue
            for (j in 0 until cs.length()) add(s to cs.getJSONObject(j))
        }
    }

    @Test
    fun `no case opens on nothing`() {
        val root = root()
        var cases = 0
        for ((service, case) in cases(root)) {
            cases++
            val papers = case.optJSONArray("papers") ?: JSONArray()
            if (papers.length() > 0) continue
            val reason = listOf(
                case.optString("notice"),
                case.optString("noDocs"),
                service.optString("noDocs"),
            ).any { it.isNotBlank() }
            assertTrue(
                "${service.getString("id")}/${case.getString("id")}: no papers and no reason - the case opens on nothing",
                reason,
            )
        }
        assertTrue("expected the reviewed catalogue's cases", cases > 140)
    }

    @Test
    fun `every paper can answer its own page`() {
        val root = root()
        var papers = 0
        for ((service, case) in cases(root)) {
            val ps = case.optJSONArray("papers") ?: continue
            for (k in 0 until ps.length()) {
                val p = ps.getJSONObject(k)
                papers++
                val name = p.optString("name")
                assertTrue("${service.getString("id")}: a paper with no name", name.isNotBlank())
                assertTrue(
                    "${service.getString("id")} / $name: nothing for its page to show",
                    listOf("what", "from", "how", "fee").any { p.optString(it).isNotBlank() },
                )
            }
        }
        assertTrue("expected the reviewed catalogue's papers", papers > 250)
    }

    @Test
    fun `a request data field is never in the papers list`() {
        val root = root()
        for ((service, case) in cases(root)) {
            val ps = case.optJSONArray("papers") ?: continue
            for (k in 0 until ps.length()) {
                val p = ps.getJSONObject(k)
                assertTrue(
                    "${service.getString("id")}/${case.getString("id")}: a kind=data entry is still a paper -> ${p.optString("name")}",
                    p.optString("kind") != "data",
                )
            }
        }
    }

    @Test
    fun `a fee row with no price says it is not published`() {
        val root = root()
        for ((service, case) in cases(root)) {
            val fs = case.optJSONArray("fees") ?: continue
            for (k in 0 until fs.length()) {
                val f = fs.getJSONObject(k)
                if (f.isNull("price") || f.optString("price").isBlank()) {
                    assertTrue(
                        "${service.getString("id")}/${case.getString("id")}: a fee row with no price and no state",
                        f.optString("state").isNotBlank(),
                    )
                }
            }
        }
    }
}
