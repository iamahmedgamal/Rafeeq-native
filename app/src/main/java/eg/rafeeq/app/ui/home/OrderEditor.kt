package eg.rafeeq.app.ui.home

/** HomeHub.jsx:84, 93-100, 128-130: card reordering as pure functions. Persisted under rfq_home_order. */
object OrderEditor {
    /** moveCard (keyboard / arrow fallback): swap with the neighbour, null when out of range. */
    fun move(ids: List<String>, id: String, dir: Int): List<String>? {
        val i = ids.indexOf(id); val j = i + dir
        if (i < 0 || j < 0 || j >= ids.size) return null
        return ids.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
    }

    /** finishDrag: remove the dragged id and insert it at `to`. Null when nothing changed. */
    fun drop(ids: List<String>, id: String, to: Int?): List<String>? {
        val from = ids.indexOf(id)
        if (from < 0 || to == null || to == from) return null
        // A stale drag target past the end (list shrank mid-drag) clamps
        // instead of throwing on add().
        val target = to.coerceIn(0, ids.size - 1)
        if (target == from) return null
        return ids.toMutableList().also { it.removeAt(from); it.add(target, id) }
    }

    /** Index of the card whose centre is nearest the pointer; ties keep the earlier index; `current` when there are no cards. */
    fun nearest(centers: List<Pair<Float, Float>?>, x: Float, y: Float, current: Int): Int {
        var best = current; var bd = 1e9
        centers.forEachIndexed { idx, c ->
            if (c == null) return@forEachIndexed
            val d = Math.hypot((x - c.first).toDouble(), (y - c.second).toDouble())
            if (d < bd) { bd = d; best = idx }
        }
        return best
    }
}
