package eg.rafeeq.trains

import android.content.Context
import eg.rafeeq.app.storage.PrefsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The on-device trip log, finally real (it used to be a no-op stub: the weekly
 * summary worker read it, but nothing ever wrote to it, so the summary stayed
 * silent forever).
 *
 * Storage: the app's own key/value store ([PrefsStore], "rafeeq_local") — the
 * same pattern the rest of the app uses for local data (see app/storage/:
 * [eg.rafeeq.app.storage.KeyValueStore], [eg.rafeeq.app.storage.HomeOrderStore]).
 * Deliberately NOT a Room table: this is user data, not cache, so it must not
 * be wiped by a trains-cache clear and must not force a [TrainsDatabase]
 * version bump + migration for one small log. (The "native keeps it in Room"
 * note in TrainsRepository.kt predates this and is corrected there.)
 *
 * Shape: one JSON array under key [KEY], newest last. One entry per followed
 * train — the label carries the train number + date, so logging the same trip
 * train — the label carries the train number + date, so logging the same trip
 * twice (follow, then GPS arrival at the destination) upserts instead of
 * double-counting. An arrival upsert also moves the entry's timestamp to the
 * completion time, so a trip planned on Monday for Friday counts in the week
 * it happened, not the week it was planned.
 *
 * - Entries older than 90 days are pruned on every write; the list is capped
 *   at 200 entries (oldest dropped first) so the value stays small.
 * - A corrupt document reads as empty and is rewritten on the next log call:
 *   the log is non-critical, and a corrupt log must never crash the summary.
 * - Cost is the cheapest class fare ENR returned for the trip, or 0.0 when
 *   ENR returned no fare: 0.0 means "fare unknown", not "free" — the weekly
 *   total only ever sums fares that were actually read.
 */
class SharedPrefsTripLogStore(context: Context) : TripLogStore {

    private val store = PrefsStore(context.applicationContext)

    override suspend fun lastWeekSummary(): WeekTripSummary = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val weekAgo = now - 7L * 24 * 60 * 60 * 1000
        val recent = readAll().filter { it.atEpochMs >= weekAgo }
        if (recent.isEmpty()) return@withContext WeekTripSummary(0, 0.0, null)
        val mostUsed = recent
            .groupingBy { it.labelAr.substringBefore(" · قطار").ifBlank { it.labelAr } }
            .eachCount()
            .maxByOrNull { it.value }?.key
        WeekTripSummary(
            tripCount = recent.size,
            totalSpentEgp = recent.sumOf { it.costEgp },
            mostUsedRouteAr = mostUsed,
        )
    }

    override suspend fun logTrip(labelAr: String, costEgp: Double) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val kept = readAll()
            .filter { it.atEpochMs >= now - PRUNE_AFTER_MS } // drop entries older than 90 days
            .filter { it.labelAr != labelAr }               // upsert: same trip logged twice = one entry
            .toMutableList()
        kept += TripLogEntry(labelAr, costEgp, now)
        while (kept.size > MAX_ENTRIES) kept.removeAt(0)
        writeAll(kept)
    }

    private fun readAll(): List<TripLogEntry> {
        val raw = store.get(KEY) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val label = o.optString("labelAr").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                TripLogEntry(label, o.optDouble("costEgp", 0.0), o.optLong("atEpochMs", 0L))
            }
        }.getOrDefault(emptyList())
    }

    private fun writeAll(entries: List<TripLogEntry>) {
        val array = JSONArray()
        for (e in entries) {
            array.put(JSONObject().apply {
                put("labelAr", e.labelAr)
                put("costEgp", e.costEgp)
                put("atEpochMs", e.atEpochMs)
            })
        }
        store.set(KEY, array.toString())
    }

    private data class TripLogEntry(val labelAr: String, val costEgp: Double, val atEpochMs: Long)

    companion object {
        /** Same key style as the other rfq_* keys in the app store. */
        const val KEY = "rfq_trip_log"
        const val MAX_ENTRIES = 200
        const val PRUNE_AFTER_MS = 90L * 24 * 60 * 60 * 1000
    }
}
