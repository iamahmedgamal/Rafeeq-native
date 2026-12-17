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
        chk(r != null && r.steps == e["steps"] && r.fare == (e["fare"] as Double?)?.toInt() && r.fareConfirmed == e["fareConfirmed"] && r.minutes == (e["minutes"] as Double).toInt() && r.networkName == e["networkName"] && r.interchangeStations == e["interchangeStations"] && r.otherFareUnpublished == e["otherFareUnpublished"]) { "lrt ${c["id"]} ${c["a"]}->${c["b"]}" }
    }
    // Legacy BRT names (interchange hint inside the name) must still solve to the clean station.
    val legacyBrt = mapOf(
        "المرج (تبادلية مترو 1)" to "المرج",
        "عدلي منصور (تبادلية مترو 3 وLRT)" to "عدلي منصور",
        "المشير طنطاوي (مونوريل)" to "المشير طنطاوي",
        "الزهراء (مترو 1)" to "الزهراء",
        "صن كابيتال (طريق الفيوم)" to "صن كابيتال",
    )
    for ((old, clean) in legacyBrt) {
        chk(data.canonicalBrtStation(old) == clean) { "brt legacy $old" }
        val r = data.solveBrtRoute(old, "بهتيم")
        chk(r != null && r.from == clean) { "brt legacy route $old" }
    }
    chk(data.solveBrtRoute("المرج (تبادلية مترو 1)", "المرج") == null) { "brt legacy same station" }
    // No official page publishes a monorail fare: east/west must stay null at every count
    // (the old unofficial 20/40/55/80 ladder must not come back); LRT ladder stays published.
    for (count in listOf(1, 5, 10, 15, 22)) {
        chk(data.lrtOrMonorailFare("monorail_east", count) == null) { "monorail_east fare null $count" }
        chk(data.lrtOrMonorailFare("monorail_west", count) == null) { "monorail_west fare null $count" }
    }
    // Interchange fields mirror web solveLrtOrMonorailRoute: مدينة الفنون والثقافة is shared
    // LRT/monorail_east and the monorail fare is unpublished, so an LRT trip through it carries
    // otherFareUnpublished; a plain LRT trip and a monorail trip (other operator publishes) do not.
    val viaInterchange = data.solveLrtOrMonorailRoute("lrt", "عدلي منصور", "مدينة الفنون والثقافة")
    chk(viaInterchange != null && viaInterchange.interchangeStations == listOf("مدينة الفنون والثقافة") && viaInterchange.otherFareUnpublished) { "lrt interchange unpublished" }
    val plain = data.solveLrtOrMonorailRoute("lrt", "عدلي منصور", "العبور")
    chk(plain != null && plain.interchangeStations.isEmpty() && !plain.otherFareUnpublished) { "lrt plain no interchange" }
    val mono = data.solveLrtOrMonorailRoute("monorail_east", "استاد القاهرة", "مدينة الفنون والثقافة")
    chk(mono != null && mono.interchangeStations == listOf("مدينة الفنون والثقافة") && !mono.otherFareUnpublished) { "monorail interchange other published" }
    chk(data.lrtOrMonorailFare("lrt", 3) == 10 && data.lrtOrMonorailFare("lrt", 7) == 15 && data.lrtOrMonorailFare("lrt", 8) == 20) { "lrt fare ladder" }
    println("solver parity: $n checks, $fails failures"); return fails
    }

private fun res(n: String): String = object {}.javaClass.getResource("/$n")!!.readText()

class SolverParityTest { @org.junit.Test fun matchesLegacyJs() { org.junit.Assert.assertEquals(0, runSolverParity()) } }
