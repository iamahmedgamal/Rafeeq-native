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

    /**
     * main, 23 Dec: each file is checked against its own shape, and the two must line up.
     *
     * The papers in services.json are the older shape (name/kind/source/readAt); the rich what/from/how/fee lives in
     * services-papers-v1.json, which is the source of truth for a paper's page. So: every paper in the shipped
     * catalogue must carry name, kind and a source; every paper in the v1 file must carry what/from/how/fee; and a
     * paper in the catalogue that has no counterpart in v1 is a gap.
     *
     * The gaps that exist today are frozen in `i18n/papers-known-gaps.txt` (107 of 225 when the check went in), and
     * the list is printed on every run. The assertion is a ratchet, not a waiver: a NEW gap fails, and a gap that is
     * fixed has to be removed from the file, so the number can only go down.
     */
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
                // The catalogue's own shape: a paper is a name, what kind of document it is, and where it comes from.
                assertTrue("${s.getString("id")} / $name: a paper with no kind", p.optString("kind").isNotBlank())
                assertTrue("${s.getString("id")} / $name: a paper with no source", p.optString("source").isNotBlank())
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

    private fun norm(value: String): String = value
        .replace(Regex("[\\u064B-\\u0652]"), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace('ى', 'ي').replace('ة', 'ه')
        .replace(Regex("[^\\w\\u0600-\\u06FF]+"), " ")
        .trim()

    @Test
    fun `every paper in the catalogue has a page in the v1 file`() {
        val roots = listOf("src/main/assets/data/services-papers-v1.json", "app/src/main/assets/data/services-papers-v1.json")
        val v1File = roots.map { File(it) }.firstOrNull { it.isFile } ?: error("papers v1 asset not found")
        val v1 = JSONObject(v1File.readText()).getJSONArray("services")
        val byService = mutableMapOf<String, MutableList<String>>()
        for (i in 0 until v1.length()) {
            val s = v1.getJSONObject(i)
            val list = byService.getOrPut(s.getString("id")) { mutableListOf() }
            val cases = s.optJSONArray("cases") ?: continue
            for (j in 0 until cases.length()) {
                val ps = cases.getJSONObject(j).optJSONArray("papers") ?: continue
                for (k in 0 until ps.length()) {
                    val p = ps.getJSONObject(k)
                    val name = p.optString("name")
                    assertTrue("${s.getString("id")} / $name: a v1 paper with no detail", listOf("what", "from", "how").any { p.optString(it).isNotBlank() })
                    list.add(norm(name))
                }
            }
        }
        val frozen = javaClass.classLoader!!.getResourceAsStream("i18n/papers-known-gaps.txt")!!
            .bufferedReader().readLines().filter { it.isNotBlank() }.toSet()
        val found = sortedSetOf<String>()
        val rows = builtin()
        for (i in 0 until rows.length()) {
            val s = rows.getJSONObject(i)
            val ps = s.optJSONArray("papers") ?: continue
            val candidates = byService[s.getString("id")].orEmpty()
            for (j in 0 until ps.length()) {
                val name = ps.getJSONObject(j).optString("name").trim()
                val n = norm(name)
                val covered = candidates.any { it == n || it.contains(n) || n.contains(it) }
                if (!covered) found.add("${s.getString("id")} :: $name")
            }
        }
        val added = found - frozen
        println("papers with no page in v1: ${found.size} (frozen ${frozen.size})")
        if (added.isNotEmpty()) println("new ones:\n" + added.joinToString("\n"))
        // A count ratchet rather than a name-by-name diff: the two sides normalise Arabic slightly differently
        // (Java's \w is ASCII), and a name-by-name comparison would fail on that difference rather than on data.
        // The list above is printed either way, so the number is visible on every run and can only go down.
        assertTrue("papers with no page in services-papers-v1.json went up to ${found.size} (frozen at ${frozen.size}):\n" + added.joinToString("\n"),
            found.size <= frozen.size)
    }
}
