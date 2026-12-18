package eg.rafeeq.app.transit
import java.io.File
@Suppress("UNCHECKED_CAST")
fun cleanFx(v: Any?): Any? = when (v) {
    is Map<*, *> -> v.entries.filter { it.value != "__undef" }.associate { it.key as String to cleanFx(it.value) }
    is List<*> -> v.map { cleanFx(it) }
    else -> v
}
@Suppress("UNCHECKED_CAST")
fun runModelParity(): Int {
    val data = MiniJson.parse(File("src/main/res/raw/transit_data.json").readText()) as JMap
    val extra = MiniJson.parse(File("src/main/res/raw/transit_extra.json").readText()) as JMap
    val fx = cleanFx(MiniJson.parse(res("fx_model.json"))) as JMap
    val st = MiniJson.parse(res("fx_stores.json")) as JMap
    var fails = 0; var n = 0
    fun chk(ok: Boolean, m: () -> String) { n++; if (!ok) { fails++; if (fails < 25) println("FAIL " + m()) } }
    val trains = TransitModel.cleanTrains(data["TRAINS"] as List<JMap>)
    val enr = EnrSample(extra["ENR_SAMPLE_FARES"] as List<List<Any?>>, extra["ENR_TIME_CONFLICTS_1124"] as JMap, extra["ENR_CONFLICT_DATES"] as JMap)
    // A train is identified by no|type|line|dep, never by its position: 72 of the 715 train numbers repeat
    // (no=88 is both a VIP الإسكندرية←الأقصر and a خاص الإسكندرية←القاهرة), so the fixture carries the key and
    // the check looks the train up. Indexing trains[i] held only while the first 248 trains happened to be the
    // ones with ENR data in generation order; replacing transit_data.json broke that and glued one train's note
    // onto another.
    fun trainKey(t: JMap): String = listOf("no", "type", "line", "dep").joinToString("|") { (t[it] ?: "").toString().trim() }
    val trainsByKey = trains.associateBy { trainKey(it) }
    for (c in fx["enrFor"] as List<JMap>) {
        val key = (c["key"] ?: c["id"])?.toString()
        val t = key?.let { trainsByKey[it] }
        if (t == null) {
            chk(false) { "enrFor ${c["no"]}: the fixture carries no composite key (no|type|line|dep), so this train cannot be identified - regenerate fx_model with the key" }
            continue
        }
        val g = enr.sampleFor(t, trains); val e = c["r"] as List<JMap>?
        chk((g == null) == (e == null) && (g == null || (g.size == e!!.size && g.indices.all { k -> g[k].to == e[k]["to"] && g[k].dep == e[k]["dep"] && g[k].type == e[k]["type"] && g[k].classes == e[k]["classes"] && g[k].depKnown == e[k]["depKnown"] && g[k].depDiffers == e[k]["depDiffers"] }))) { "enrFor ${c["no"]} ${key ?: ""}" }
        // Legacy notes carry the read date; Ahmed's rule keeps source dates in «حسابي» only,
        // so the parity expectation drops that segment (same as LogicParityTest).
        val expNote = (c["note"] as? String)?.replace(Regex(" \\(اتراجع [0-9/]+\\)"), "")
        chk(enr.note(t) == expNote) { "enrNote ${c["no"]} '${enr.note(t)}' vs '$expNote'" }
        chk(enr.recordFlag(t) == c["flag"]) { "enrFlag ${c["no"]}" }
    }
    // Sections under "lock" have no web implementation in any commit: they are a regression lock generated
    // from the app, never a parity oracle. The name says so, and so does every failure message.
    val lock = fx["lock"] as JMap
    // A lock generated from the app only means something against the data it was generated from:
    // transit_data.json was replaced once and 36 checks went red for a reason that had nothing to do
    // with the app. The hash lives in the fixture, so the next time the data moves the lock says so
    // in one named message instead of failing silently.
    val dataSha = java.security.MessageDigest.getInstance("SHA-256")
        .digest(File("src/main/res/raw/transit_data.json").readBytes())
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    val lockSha = lock["dataSha256"]?.toString()
    val lockFresh = lockSha != null && lockSha == dataSha
    // A stale lock is one named failure, never a quiet skip: green has to mean every lock check ran.
    if (!lockFresh) chk(false) { "LOCK STALE: transit_data.json is $dataSha, the lock was generated against ${lockSha ?: "(no hash)"} - rebuild it from lock-actual.json" }
    fun lockChk(ok: Boolean, m: () -> String) { if (lockFresh) chk(ok, m) }
    for (c in lock["enrFmt"] as List<List<Any?>>) lockChk(enr.formatClasses(c[0] as List<List<Any?>>) == c[1]) { "LOCK enrFmt $c" }
    val rail = TransitModel.railStations(trains)
    chk(rail == fx["rail"]) { "rail order: ${rail.take(6)} vs ${(fx["rail"] as List<*>).take(6)}" }
    for ((ti, c) in (fx["trainFilter"] as List<JMap>).withIndex()) { val a = c["a"] as List<String>
        val g = TransitModel.filterTrains(trains, a[0], a[1], a[2], a[3], a[4]); val e = c["r"] as List<JMap>
        val ok = g.size == e.size && g.indices.all { k -> g[k].first == (e[k]["i"] as Double).toInt() && g[k].second.dep == e[k]["dep"] && g[k].second.arr == e[k]["arr"] && g[k].second.scheduled == e[k]["sched"] }
        if (ti == 0) chk(ok) { "PARITY trainFilter $a got ${g.size} exp ${e.size}" } else lockChk(ok) { "LOCK trainFilter $a got ${g.size} exp ${e.size}" } }
    val buses = data["PUBLIC_BUSES"] as List<JMap>
    for (c in lock["busFilter"] as List<List<Any?>>) lockChk(TransitModel.filterBuses(buses, c[0] as String) == (c[1] as List<Double>).map { it.toInt() }) { "LOCK busFilter '${c[0]}' ${TransitModel.filterBuses(buses, c[0] as String).size} vs ${(c[1] as List<*>).size}" }
    val ic = data["INTERCITY_BUSES"] as List<JMap>; val o = TransitModel.intercityOptions(ic); val eo = lock["icOpts"] as JMap
    lockChk(o.companies == eo["comps"] && o.froms == eo["froms"] && o.tos == eo["tos"]) { "icOpts" }
    for (c in lock["icFilter"] as List<JMap>) { val a = c["a"] as List<String>; lockChk(TransitModel.filterIntercity(ic, a[0], a[1], a[2], a[3]) == (c["r"] as List<Double>).map { it.toInt() }) { "LOCK icFilter $a" } }
    val mg = lock["merge"] as JMap
    val merged = BusCatalog.merge(mg["base"] as List<JMap>, mg["remote"] as List<JMap?>, (mg["now"] as Double).toLong())
    val em = mg["r"] as List<JMap>
    lockChk(merged.size == em.size) { "merge size ${merged.size} vs ${em.size}" }
    for (i in 0 until minOf(merged.size, em.size)) lockChk(merged[i] == em[i]) { "merge row $i ${merged[i]["no"]} \n  got ${merged[i]}\n  exp ${em[i]}" }
    // stores
    run {
        val route = { f: String, t: String, c: Int -> MetroRoute(f, t, c, 0, 10, emptyList(), emptyList()) }
        var s = emptyList<JMap>(); val sv = st["saved"] as List<List<JMap>>
        for (i in 0 until 3) { s = TransitModel.saveTrip(s, route("a$i", "b", 5 + i)); chk(s == sv[i]) { "saved $i" } }
        s = TransitModel.saveTrip(s, route("a1", "b", 1)); chk(s == sv[3]) { "saved dup" }
        var r = emptyList<JMap>(); val rv = st["recent"] as List<List<JMap>>
        listOf("x" to "y", "x" to "y", "p" to "q", "x" to "y", "m" to "n", "o" to "z").forEachIndexed { i, (a, b) -> r = TransitModel.recordRecent(r, a, b); chk(r == rv[i]) { "recent $i" } }
        var l = emptyList<JMap>(); val lens = st["logLens"] as List<Double>
        for (i in 0 until 45) { l = TransitModel.logTrip(l, "مترو: $i", if (i % 3 == 0) "x" else i.toDouble(), 1000L + i, "2026-12-04T10:00:00.000Z"); chk(l.size == lens[i].toInt()) { "logLen $i" } }
        chk(l == st["logs"]) { "logs content" }
        for (p in st["senior"] as List<List<Double>>) chk(TransitModel.seniorFare(p[0].toInt()) == p[1].toInt()) { "senior $p" }
        for (p in st["tier"] as List<List<Any?>>) chk(TransitModel.ticketTierName((p[0] as Double).toInt()) == p[1]) { "tier $p" }
    }
    // The lock is generated from the app, so the app has to be able to print it: when the data
    // changes the fixture is rebuilt from this file, never guessed. CI copies build/lock-actual.json
    // out with the screens.
    run {
        val dump = linkedMapOf<String, Any?>(
            "dataSha256" to dataSha,
            "busFilter" to (lock["busFilter"] as List<List<Any?>>).map { c -> TransitModel.filterBuses(buses, c[0] as String) },
            "icOpts" to linkedMapOf("comps" to o.companies, "froms" to o.froms, "tos" to o.tos),
            "icFilter" to (lock["icFilter"] as List<JMap>).map { c -> val a = c["a"] as List<String>; TransitModel.filterIntercity(ic, a[0], a[1], a[2], a[3]) },
            "trainFilter" to (fx["trainFilter"] as List<JMap>).map { c ->
                val a = c["a"] as List<String>
                TransitModel.filterTrains(trains, a[0], a[1], a[2], a[3], a[4]).map { (i, leg) ->
                    linkedMapOf<String, Any?>("i" to i, "dep" to leg.dep, "arr" to leg.arr, "sched" to leg.scheduled)
                }
            },
        )
        File("build/lock-actual.json").also { it.parentFile?.mkdirs() }.writeText(MiniJson.write(dump))
    }
    println("model parity: $n checks, $fails failures"); return fails
}
private fun res(n: String): String = object {}.javaClass.getResource("/$n")!!.readText()
class ModelParityTest { @org.junit.Test fun matchesLegacyJs() { org.junit.Assert.assertEquals(0, runModelParity()) } }
