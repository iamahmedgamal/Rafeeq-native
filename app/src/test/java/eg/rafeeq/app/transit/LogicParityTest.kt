package eg.rafeeq.app.transit
import java.io.File

@Suppress("UNCHECKED_CAST")
fun runLogicParity(): Int {
    val fx = MiniJson.parse(res("transit_fx_logic.json")) as JMap
    var fails = 0; var n = 0
    fun chk(ok: Boolean, m: () -> String) { n++; if (!ok) { fails++; if (fails < 25) println("FAIL " + m()) } }
    fun L(k: String) = fx[k] as List<Any?>
    fun d(v: Any?): Double = if (v is String) Double.NaN else v as Double
    for (c in L("prices")) { c as JMap; val r = c["r"] as JMap
        // Legacy labels carry the read date; Ahmed's rule keeps source dates in
        // «حسابي» only, so the parity expectation drops that segment.
        val label = (c["label"] as? String)?.replace(Regex("، اتقرا يوم [0-9/]+"), "")
        chk(RoutePrice.routePriceLabel(r) == label && RoutePrice.routePriceValid(r) == c["valid"]) { "price ${RoutePrice.routePriceLabel(r)} vs $label" } }
    val hq = fx["hubQ"] as JMap; val cities = hq["cities"] as List<String>; val qs = hq["qs"] as List<String>
    for (c in L("hubs")) { c as JMap
        val nr = Hubs.normalize(c["h"] as JMap?, (c["i"] as Double).toInt())
        chk(nr == c["n"].let { if (it == null) emptyMap<String, Any?>() else it }.let { e -> e as JMap } ) { "hub normalize ${c["i"]}" }
        cities.forEachIndexed { i, city -> chk(Hubs.matchesCity(nr, city) == (c["c"] as List<Any?>)[i]) { "city $city ${c["i"]}" } }
        qs.forEachIndexed { i, q -> chk(Hubs.matchesSearch(nr, q) == (c["s"] as List<Any?>)[i]) { "search '$q' ${c["i"]}" } }
    }
    val mod = fx["mod"] as JMap
    for (v in mod["vote"] as List<List<Any?>>) { val a = v[0] as List<Any?>; chk(Moderation.makeVoteId(a[0] as String, (a[1] as? Double) ?: (a[1] as? String)?.toDouble(), a[2] as String) == v[1]) { "vote $a ${v[1]}" } }
    for (s in mod["status"] as List<List<Any?>>) chk(Moderation.computeNextRouteStatus(s[0] as String?, (s[1] as Double).toInt(), (s[2] as Double).toInt()) == s[3]) { "status $s" }
    for (s in mod["can"] as List<List<Any?>>) chk(Moderation.canSubmitTransitAction((s[0] as Double?)?.toLong(), (s[1] as Double).toLong()) == s[2]) { "can $s" }
    for (s in mod["fareRows"] as List<List<Any?>>) chk(Moderation.fareReviewed(s[0] as JMap?) == s[1]) { "fare $s" }
    for (c in L("legs")) { c as JMap
        val steps = (c["steps"] as List<JMap>).map { Step(it["station"] as String, it["line"] as String?) }
        val got = MetroPresentation.legs(steps).map { mapOf("line" to it.line, "stations" to it.stations) }
        chk(got == c["legs"]) { "legs ${steps.first()}" } }
    for (k in L("keys")) { k as List<Any?>; chk(Catalog.searchKey(k[0]) == k[1]) { "key ${k[0]} -> ${Catalog.searchKey(k[0])} vs ${k[1]}" } }
    for (k in L("coords")) { k as List<Any?>; chk(Catalog.hasCoordinates(k[0] as JMap?) == k[1]) { "coords $k" } }
    for (k in L("period")) { k as List<Any?>; chk(Catalog.trainDeparturePeriod(k[0]) == k[1]) { "period $k" } }
    for (c in L("legsT")) { c as JMap; val r = c["r"] as JMap?
        val g = Catalog.trainLeg(c["t"] as JMap, c["f"].toString(), c["to"].toString())
        if (r == null) { chk(g == null) { "trainLeg null ${(c["t"] as JMap)["no"]}" }; continue }
        chk(g != null && g.scheduled == r["scheduled"] && g.dep == r["dep"] && g.arr == r["arr"] && g.from == r["from"] && g.to == r["to"] && g.stopTimes == (r["stopTimes"] as List<Any?>) && g.stops == r["stops"]) { "trainLeg ${(c["t"] as JMap)["no"]} ${c["f"]}->${c["to"]}" } }
    val pools = L("pools") as List<JMap>
    for (c in L("near")) { c as JMap
        val tt = listOf(1 to 3, 2 to 5, 1 to 1)
        tt.forEachIndexed { i, (pk, tot) ->
            val g = Nearest.across(pools, d(c["a"]), d(c["b"]), pk, tot); val e = (c["r"] as List<List<JMap>>)[i]
            chk(g.size == e.size && g.indices.all { g[it].name == e[it]["name"] && g[it].kind == e[it]["kind"] && Math.abs(g[it].km - (e[it]["km"] as Double)) < 1e-9 && g[it].url == e[it]["url"] }) { "near ${c["a"]},${c["b"]} $pk/$tot got ${g.map { it.name }} exp ${e.map { it["name"] }}" } } }
    for (k in L("dist")) { k as List<Any?>; val km = d(k[0]); chk(Nearest.distanceLabel(km) == k[1] && Nearest.distanceLabel(km, "en") == k[2]) { "dist $k got ${Nearest.distanceLabel(km)}" } }
    for (k in L("dmy")) { k as List<Any?>; chk(DateFormat.dmy(k[0] as String) == k[1]) { "dmy $k" } }
    for (k in L("hav")) { k as List<Any?>; val a = k[0] as List<Double>; chk(Math.abs(Nearest.haversineKm(a[0], a[1], a[2], a[3]) - (k[1] as Double)) < 1e-9 && Nearest.mapsDirectionsUrl(a[2], a[3]) == k[2]) { "hav $k" } }
    println("logic parity: $n checks, $fails failures"); return fails
}

private fun res(n: String): String = object {}.javaClass.getResource("/$n")!!.readText()

class LogicParityTest { @org.junit.Test fun matchesLegacyJs() { org.junit.Assert.assertEquals(0, runLogicParity()) } }
