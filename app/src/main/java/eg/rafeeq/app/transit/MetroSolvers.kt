package eg.rafeeq.app.transit

import kotlin.math.max
import kotlin.math.roundToInt

data class Step(val station: String, val line: String?)
data class Interchange(val station: String, val from: String?, val to: String?)
data class MetroRoute(val from: String, val to: String, val count: Int, val minutes: Int, val fare: Int, val interchanges: List<Interchange>, val steps: List<Step>)
data class BrtRoute(val from: String, val to: String, val count: Int, val fare: Int?, val minutes: Int, val steps: List<String>)
data class LrtRoute(val networkName: String, val from: String, val to: String, val count: Int, val fare: Int?, val fareConfirmed: Boolean, val minutes: Int, val steps: List<Map<String, Any?>>, val interchangeStations: List<String>, val otherFareUnpublished: Boolean)

class TransitData(val root: Map<String, Any?>) {
    val evidence = TransitEvidence(root)
    private fun m(k: String): Map<String, Any?> = T.jmap(root[k])
    val metroLines get() = m("METRO_LINES")
    val brtStations: List<String> get() = T.jstrings(m("BRT_ROUTE")["stations"])
    val lrtAndMonorail: List<Map<String, Any?>> get() = T.jmaps(root["LRT_AND_MONORAIL"])
    fun lineStations(id: String): List<String> = T.jstrings(T.jmap(metroLines[id])["stations"])
    fun lineBranch(id: String): List<String> = T.jstrings(T.jmap(metroLines[id])["branch"])

    private class Node(val station: String, val line: String?, val cost: Double, val changes: Int, val prev: Node?)

    /** Port of solveMetroRoute (legacy src/data/transit.js). */
    fun solveMetroRoute(from: String?, to: String?, includeLine4: Boolean = false): MetroRoute? {
        if (from.isNullOrEmpty() || to.isNullOrEmpty() || from == to) return null
        val adj = LinkedHashMap<String, MutableList<Pair<String, String>>>()
        fun link(a: String, b: String, line: String) { adj.getOrPut(a) { ArrayList() }.add(b to line); adj.getOrPut(b) { ArrayList() }.add(a to line) }
        fun addLine(arr: List<String>, line: String) { for (i in 0 until arr.size - 1) link(arr[i], arr[i + 1], line) }
        addLine(lineStations("line1"), "line1"); addLine(lineStations("line2"), "line2"); addLine(lineStations("line3"), "line3"); addLine(lineBranch("line3"), "line3")
        if (includeLine4) addLine(lineStations("line4"), "line4")
        val pace = MetroLines.PACE
        val penalty = 3
        val best = HashMap<String, Node>()
        var frontier = ArrayList<Node>(); frontier.add(Node(from, null, 0.0, 0, null))
        var goal: Node? = null
        while (frontier.isNotEmpty()) {
            frontier = ArrayList(frontier.sortedWith(compareBy<Node> { it.cost }.thenBy { it.changes }))
            val cur = frontier.removeAt(0)
            val key = cur.station + "|" + cur.line
            val seen = best[key]
            if (seen != null && seen.cost <= cur.cost) continue
            best[key] = cur
            if (cur.station == to) { goal = cur; break }
            for ((n, line) in adj[cur.station] ?: emptyList()) {
                val change = cur.line != null && cur.line != line
                frontier.add(Node(n, line, cur.cost + 1 + (if (change) penalty else 0), cur.changes + (if (change) 1 else 0), cur))
            }
        }
        if (goal == null) return null
        val path = ArrayList<Step>(); var n: Node? = goal
        while (n != null) { path.add(0, Step(n.station, n.line)); n = n.prev }
        val steps = path.mapIndexed { i, p -> Step(p.station, if (i == 0 && path.size > 1) path[1].line else p.line) }
        val inter = ArrayList<Interchange>()
        for (i in 1 until steps.size - 1) if (steps[i].line != steps[i + 1].line) inter.add(Interchange(steps[i].station, steps[i].line, steps[i + 1].line))
        val count = steps.size
        // Inclusive count (boarding + alighting), legacy definition — see MetroFare.
        val fare = evidence.band(count)?.regular ?: MetroFare.fareForCount(count)
        var run = 0.0
        for (i in 1 until steps.size) run += pace[steps[i].line] ?: 2.2
        val minutes = max(4, jsRound(run) + inter.size * 5)
        return MetroRoute(from, to, count, minutes, fare, inter, steps)
    }

    // Old BRT names carried the interchange hint inside the name; the clean name lives in
    // BRT_ROUTE.stations. Mirror of canonicalBrtStation in web src/data/transit.js so a saved
    // or fixture old name still solves instead of returning null (270 of 870 ordered pairs).
    private val brtLegacyNames = mapOf(
        "المرج (تبادلية مترو 1)" to "المرج",
        "عدلي منصور (تبادلية مترو 3 وLRT)" to "عدلي منصور",
        "المشير طنطاوي (مونوريل)" to "المشير طنطاوي",
        "الزهراء (مترو 1)" to "الزهراء",
        "صن كابيتال (طريق الفيوم)" to "صن كابيتال",
    )

    fun canonicalBrtStation(name: String): String? {
        val raw = name.trim()
        val list = brtStations
        if (list.contains(raw)) return raw
        brtLegacyNames[raw]?.let { return it }
        val bare = raw.replace(Regex("\\s*\\([^)]*\\)\\s*$"), "").trim()
        return if (list.contains(bare)) bare else null
    }

    fun solveBrtRoute(from: String, to: String): BrtRoute? {
        val list = brtStations
        val fromName = canonicalBrtStation(from); val toName = canonicalBrtStation(to)
        val i1 = list.indexOf(fromName); val i2 = list.indexOf(toName)
        if (fromName == null || toName == null || i1 == -1 || i2 == -1 || i1 == i2) return null
        val steps = if (i1 < i2) list.subList(i1, i2 + 1) else list.subList(i2, i1 + 1).reversed()
        val count = steps.size
        val fare = if (count <= 4) 5 else if (count <= 9) 10 else if (count <= 14) 15 else null
        return BrtRoute(fromName, toName, count, fare, max(5, (count - 1) * 3), steps)
    }

    // Mirror of lrtOrMonorailFare in web src/data/transit.js: no official page publishes a
    // monorail fare (east or west), so monorail returns null and the UI shows
    // «التعريفة غير معلنة» instead of an unconfirmed number. Only the LRT ladder is published.
    fun lrtOrMonorailFare(networkId: String, count: Int): Int? = when (networkId) {
        "lrt" -> if (count <= 3) 10 else if (count <= 7) 15 else 20
        else -> null
    }

    fun solveLrtOrMonorailRoute(networkId: String, from: String, to: String): LrtRoute? {
        val net = lrtAndMonorail.find { it["id"] == networkId } ?: return null
        val st = T.jmaps(net["stations"])
        val adj = LinkedHashMap<String, MutableList<String>>()
        fun link(a: String, b: String) { adj.getOrPut(a) { ArrayList() }.add(b); adj.getOrPut(b) { ArrayList() }.add(a) }
        fun addSeq(arr: List<String>) { for (i in 0 until arr.size - 1) link(arr[i], arr[i + 1]) }
        val trunk = st.filter { it["branch"].let { b -> b == null || b == "" || b == false } }.mapNotNull { it["name"] as? String }
        addSeq(trunk)
        val branches = LinkedHashMap<String, MutableList<String>>()
        st.filter { it["branch"].let { b -> !(b == null || b == "" || b == false) } }.forEach { s -> (s["name"] as? String)?.let { branches.getOrPut(s["branch"].toString()) { ArrayList() }.add(it) } }
        if (trunk.isEmpty()) return null
        branches.keys.forEach { addSeq(listOf(trunk.last()) + (branches[it] ?: emptyList())) }
        if (!adj.containsKey(from) || !adj.containsKey(to)) return null
        val seen = HashSet<String>(listOf(from)); val q = ArrayDeque<List<String>>(); q.add(listOf(from))
        var path: List<String>? = null
        while (q.isNotEmpty() && path == null) {
            val p = q.removeFirst(); val cur = p.last()
            if (cur == to) { path = p; break }
            for (nx in adj[cur] ?: emptyList()) if (seen.add(nx)) q.add(p + nx)
        }
        if (path == null) return null
        val steps = path.map { n -> st.first { it["name"] == n } }
        val count = steps.size
        val fare = lrtOrMonorailFare(networkId, count)
        val per = if (networkId == "lrt") 5 else 3
        // Mirror of solveLrtOrMonorailRoute in web src/data/transit.js: a station name that also
        // exists in another network is an interchange, not a shared ticket. The fare buys this
        // operator's ride only; carrying on with the other operator is a second ticket, and that
        // operator's fare can be unpublished (monorail fares are null in the data).
        val others = lrtAndMonorail.filter { it["id"] != networkId }
        val interchangeStations = path.filter { name -> others.any { o -> T.jmaps(o["stations"]).any { it["name"] == name } } }
        val otherFareUnpublished = others.any { o -> o["fares"] == null && T.jmaps(o["stations"]).any { interchangeStations.contains(it["name"]) } }
        return LrtRoute(T.strOr(net["name"]), from, to, count, fare, fare != null, max(5, (count - 1) * per), steps, interchangeStations, otherFareUnpublished)
    }

    companion object {
        /** JS Math.round: ties go toward +infinity. */
        fun jsRound(x: Double): Int = Math.floor(x + 0.5).toInt()
    }
}
