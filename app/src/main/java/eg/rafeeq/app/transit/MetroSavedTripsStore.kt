package eg.rafeeq.app.transit

import eg.rafeeq.app.storage.KeyValueStore

/**
 * Local-only store for frequent metro trips (e.g. "السادات -> المعادي") plus pure direction
 * helpers along a metro line. Kept on-device so account sync schema stays unchanged.
 */
object MetroSavedTripsStore {
    const val KEY = "rfq_metro_saved_trips_v1"
    const val MAX_TRIPS = 8

    data class Trip(val from: String, val to: String, val label: String = "") {
        val id: String get() = "$from\u2192$to"
    }

    fun parse(raw: String?): List<Trip> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split("\t")
            if (p.size < 2) return@mapNotNull null
            val from = clean(p[0]).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val to = clean(p[1]).takeIf { it.isNotEmpty() && it != from } ?: return@mapNotNull null
            val label = clean(p.getOrNull(2).orEmpty()).take(32)
            Trip(from, to, label)
        }.distinctBy { it.id }.take(MAX_TRIPS).toList()
    }

    fun encode(trips: List<Trip>): String = trips
        .filter { it.from.isNotBlank() && it.to.isNotBlank() && it.from != it.to }
        .distinctBy { it.id }
        .take(MAX_TRIPS)
        .joinToString("\n") { "${clean(it.from)}\t${clean(it.to)}\t${clean(it.label).take(32)}" }

    fun add(current: List<Trip>, from: String, to: String, label: String = ""): List<Trip> {
        val f = clean(from); val t = clean(to)
        if (f.isEmpty() || t.isEmpty() || f == t) return current
        val next = Trip(f, t, clean(label).take(32))
        return (listOf(next) + current.filterNot { it.id == next.id }).take(MAX_TRIPS)
    }

    fun remove(current: List<Trip>, from: String, to: String): List<Trip> =
        current.filterNot { it.from == from && it.to == to }

    fun read(store: KeyValueStore): List<Trip> = parse(store.get(KEY))
    fun write(store: KeyValueStore, trips: List<Trip>) = store.set(KEY, encode(trips))

    /**
     * Given an ordered list of stations on one metro line and two stations [from] -> [to] on it,
     * returns the terminal station name indicating the train's travel direction (or null if either
     * station is absent or equal).
     */
    fun trainDirection(lineStations: List<String>, from: String, to: String): String? {
        if (lineStations.size < 2 || from == to) return null
        val i = lineStations.indexOf(from)
        val j = lineStations.indexOf(to)
        if (i < 0 || j < 0 || i == j) return null
        return if (j > i) lineStations.last() else lineStations.first()
    }

    private fun clean(s: String): String = s.replace('\t', ' ').replace('\n', ' ').trim()
}
