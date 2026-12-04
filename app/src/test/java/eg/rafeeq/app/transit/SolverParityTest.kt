package eg.rafeeq.app.transit
import java.io.File


fun runSolverParity(): Int {
        val data = TransitData(MiniJson.parse(File("src/main/res/raw/transit_data.json").readText()) as Map<String, Any?>)
    @Suppress("UNCHECKED_CAST") val fx = MiniJson.parse(res("transit_fx_solvers.json")) as Map<String, List<Map<String, Any?>>>
    var fails = 0; var n = 0
    fun chk(ok: Boolean, msg: () -> String) { n++; if (!ok) { fails++; if (fails < 15) println("FAIL " + msg()) } }
    for (c in fx["metro"]!!) {
        val r = data.solveMetroRoute(c["a"] as String, c["b"] as String, c["l4"] as Boolean); val e = c["r"] as Map<String, Any?>?
        if (e == null) { chk(r == null) { "metro null ${c["a"]}" }; continue }
        if (r == null) { chk(false) { "metro got null ${c["a"]}->${c["b"]}" }; continue }
        @Suppress("UNCHECKED_CAST") val es = (e["steps"] as List<Map<String, Any?>>).map { Step(it["station"] as String, it["line"] as String?) }
        @Suppress("UNCHECKED_CAST") val ei = (e["interchanges"] as List<Map<String, Any?>>).map { Interchange(it["station"] as String, it["from"] as String?, it["to"] as String?) }
        chk(r.steps == es && r.interchanges == ei && r.count == (e["count"] as Double).toInt() && r.minutes == (e["minutes"] as Double).toInt() && r.fare == (e["fare"] as Double).toInt()) { "metro ${c["a"]}->${c["b"]}" }
    }
    for (c in fx["brt"]!!) {
        val r = data.solveBrtRoute(c["a"] as String, c["b"] as String); val e = c["r"] as Map<String, Any?>?
        if (e == null) { chk(r == null) { "brt null" }; continue }
        chk(r != null && r.steps == e["steps"] && r.fare == (e["fare"] as Double?)?.toInt() && r.minutes == (e["minutes"] as Double).toInt() && r.count == (e["count"] as Double).toInt()) { "brt ${c["a"]}" }
    }
    for (c in fx["lrt"]!!) {
        val r = data.solveLrtOrMonorailRoute(c["id"] as String, c["a"] as String, c["b"] as String); val e = c["r"] as Map<String, Any?>?
        if (e == null) { chk(r == null) { "lrt null ${c["id"]}" }; continue }
        chk(r != null && r.steps == e["steps"] && r.fare == (e["fare"] as Double?)?.toInt() && r.fareConfirmed == e["fareConfirmed"] && r.minutes == (e["minutes"] as Double).toInt() && r.networkName == e["networkName"]) { "lrt ${c["id"]} ${c["a"]}->${c["b"]}" }
    }
    println("solver parity: $n checks, $fails failures"); return fails
    }

private fun res(n: String): String = object {}.javaClass.getResource("/$n")!!.readText()

class SolverParityTest { @org.junit.Test fun matchesLegacyJs() { org.junit.Assert.assertEquals(0, runSolverParity()) } }
