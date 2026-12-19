package eg.rafeeq.trains

import android.content.Context

/**
 * The last two routes searched on the trains tab (Muse, 20 Dec, item 6 option أ).
 *
 * Only the two station ids and their order are kept - no dates, no results, no counts. A row is written when the
 * person actually searches, never when they merely open the tab, so the section stays absent until there is a real
 * search behind it. Ids are resolved back through [EnrStations] on read, so a station the app no longer ships
 * simply drops out instead of showing an id.
 */
object RecentTrainSearches {

    private const val PREFS = "trains_recent_searches"
    private const val KEY = "pairs"
    private const val LIMIT = 2

    fun record(context: Context, fromId: String?, toId: String?) {
        if (fromId.isNullOrEmpty() || toId.isNullOrEmpty() || fromId == toId) return
        val entry = "$fromId|$toId"
        val kept = readRaw(context).filter { it != entry }
        writeRaw(context, (listOf(entry) + kept).take(LIMIT))
    }

    fun read(context: Context): List<Pair<EnrStation, EnrStation>> = readRaw(context).mapNotNull { raw ->
        val parts = raw.split('|')
        if (parts.size != 2) return@mapNotNull null
        val from = EnrStations.findById(parts[0]) ?: return@mapNotNull null
        val to = EnrStations.findById(parts[1]) ?: return@mapNotNull null
        from to to
    }

    private fun readRaw(context: Context): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)?.split('\n')?.filter { it.isNotEmpty() } ?: emptyList()

    private fun writeRaw(context: Context, entries: List<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, entries.joinToString("\n")).apply()
    }
}
