package eg.rafeeq.app.transit

import kotlin.math.max
import kotlin.math.roundToInt

data class Step(val station: String, val line: String?)
data class Interchange(val station: String, val from: String?, val to: String?)
data class MetroRoute(val from: String, val to: String, val count: Int, val minutes: Int, val fare: Int, val interchanges: List<Interchange>, val steps: List<Step>)
data class BrtRoute(val from: String, val to: String, val count: Int, val fare: Int?, val minutes: Int, val steps: List<String>)
data class LrtRoute(val networkName: String, val from: String, val to: String, val count: Int, val fare: Int?, val fareConfirmed: Boolean, val minutes: Int, val steps: List<Map<String, Any?>>)

@Suppress("UNCHECKED_CAST")
class TransitData(val root: Map<String, Any?>) {
    private fun m(k: String) = root[k] as Map<String, Any?>
    private fun l(k: String) = root[k] as List<Any?>
    val metroLines get() = m("METRO_LINES")
    val brtStations: List<String> get() = ((m("BRT_ROUTE")["stations"] as? List<Any?>) ?: emptyList()).map { it as String }
    val lrtAndMonorail: List<Map<String, Any?>> get() = l("LRT_AND_MONORAIL") as List<Map<String, Any?>>
    fun lineStations(id: String): List<String> = ((metroLines[id] as Map<String, Any?>)["stations"] as List<Any?>).map { it as String }
    fun lineBranch(id: String): List<String> = ((metroLines[id] as Map<String, Any?>)["branch"] as? List<Any?>)?.map { it as String } ?: emptyList()

    private class Node(val station: String, val line: String?, val cost: Double, val changes: Int, val prev: Node?)

    /** Port of solveMetroRoute (legacy src/data/transit.js). */
    fun solveMetroRoute(from: String?, to: String?, includeLine4: Boolean = false): MetroRoute? {
        if (from.isNullOrEmpty() || to.isNullOrEmpty() || from == to) return null
        val adj = LinkedHashMap<String, MutableList<Pair<String, String>>>()
        fun link(a: String, b: String, line: String) { adj.getOrPut(a) { ArrayList() }.add(b to line); adj.getOrPut(b) { ArrayList() }.add(a to line) }
        fun addLine(arr: List<String>, line: String) { for (i in 0 until arr.size - 1) link(arr[i], arr[i + 1], line) }
        addLine(lineStations("line1"), "line1"); addLine(lineStations("line2"), "line2"); addLine(lineStations("line3"), "line3"); addLine(lineBranch("line3"), "line3")
        if (includeLine4) addLine(lineStations("line4"), "line4")
        val pace = mapOf("line1" to 2.32, "line2" to 2.0, "line3" to 2.15, "line4" to 2.2)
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
        val fare = MetroFare.fareForCount(count)
        var run = 0.0
        for (i in 1 until steps.size) run += pace[steps[i].line] ?: 2.2
        val minutes = max(4, jsRound(run) + inter.size * 5)
        return MetroRoute(from, to, count, minutes, fare, inter, steps)
    }

    fun solveBrtRoute(from: String, to: String): BrtRoute? {
        val list = brtStations
        val i1 = list.indexOf(from); val i2 = list.indexOf(to)
        if (i1 == -1 || i2 == -1 || i1 == i2) return null
        val steps = if (i1 < i2) list.subList(i1, i2 + 1) else list.subList(i2, i1 + 1).reversed()
        val count = steps.size
        val fare = if (count <= 4) 5 else if (count <= 10) 10 else if (count <= 14) 15 else null
        return BrtRoute(from, to, count, fare, max(5, (count - 1) * 3), steps)
    }

    fun lrtOrMonorailFare(networkId: String, count: Int): Int? = when (networkId) {
        "lrt" -> if (count <= 3) 10 else if (count <= 7) 15 else 20
        "monorail_east" -> if (count <= 5) 20 else if (count <= 10) 40 else if (count <= 15) 55 else 80
        else -> null
    }

    fun solveLrtOrMonorailRoute(networkId: String, from: String, to: String): LrtRoute? {
        val net = lrtAndMonorail.find { it["id"] == networkId } ?: return null
        val st = (net["stations"] as List<Map<String, Any?>>)
        val adj = LinkedHashMap<String, MutableList<String>>()
        fun link(a: String, b: String) { adj.getOrPut(a) { ArrayList() }.add(b); adj.getOrPut(b) { ArrayList() }.add(a) }
        fun addSeq(arr: List<String>) { for (i in 0 until arr.size - 1) link(arr[i], arr[i + 1]) }
        val trunk = st.filter { it["branch"].let { b -> b == null || b == "" || b == false } }.map { it["name"] as String }
        addSeq(trunk)
        val branches = LinkedHashMap<String, MutableList<String>>()
        st.filter { it["branch"].let { b -> !(b == null || b == "" || b == false) } }.forEach { branches.getOrPut(it["branch"].toString()) { ArrayList() }.add(it["name"] as String) }
        branches.keys.forEach { addSeq(listOf(trunk.last()) + branches[it]!!) }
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
        return LrtRoute(net["name"] as String, from, to, count, fare, fare != null, max(5, (count - 1) * per), steps)
    }

    companion object {
        /** JS Math.round: ties go toward +infinity. */
        fun jsRound(x: Double): Int = Math.floor(x + 0.5).toInt()
    }
}
