package eg.rafeeq.app.family

/** One quick infant log line (InfantTracker.jsx): a feed, a diaper, sleep, or a temperature. */
data class InfantEntry(
    val id: String,
    val childId: String,
    val type: String,
    val detail: String,
    val ts: Long
)

/**
 * The quick daily infant log from InfantTracker.jsx (2.10.53). Local only: one key, the newest 200 entries,
 * and a rolling 24-hour count. Nothing is uploaded and nothing is interpreted: the detail line is what the
 * parent recorded, and the temperature is whatever they typed.
 */
object InfantLog {

    const val KEY = "rfq_fam_infant_logs_v1"
    const val MAX = 200
    const val DAY_MS = 86_400_000L

    /** The words the log uses for each type. */
    fun labelFor(type: String): String = when (type) {
        "feed" -> "رضاعة"
        "diaper" -> "حفاضة"
        "sleep" -> "نوم"
        "temp" -> "حرارة"
        else -> type
    }

    /** Newest first, capped, exactly as legacy prepends and slices. */
    fun add(entries: List<InfantEntry>, entry: InfantEntry): List<InfantEntry> = (listOf(entry) + entries).take(MAX)

    fun forChild(entries: List<InfantEntry>, childId: String): List<InfantEntry> = entries.filter { it.childId == childId }

    fun withinLastDay(entries: List<InfantEntry>, now: Long): List<InfantEntry> = entries.filter { now - it.ts <= DAY_MS }

    /** The three counts the header shows for one child. */
    data class DayCounts(val feeds: Int, val diapers: Int, val sleeps: Int)

    fun counts(entries: List<InfantEntry>, childId: String, now: Long): DayCounts {
        val recent = withinLastDay(forChild(entries, childId), now)
        return DayCounts(
            feeds = recent.count { it.type == "feed" },
            diapers = recent.count { it.type == "diaper" },
            sleeps = recent.count { it.type == "sleep" }
        )
    }

    /** The detail line a stopped feed timer writes: the minutes are at least one, as legacy rounds them. */
    fun feedDetail(startedAt: Long, now: Long, note: String): String {
        val minutes = maxOf(1L, Math.round((now - startedAt) / 60_000.0))
        return "رضاعة (" + minutes + " دقيقة)" + (if (note.isNotBlank()) " · " + note.trim() else "")
    }

    fun tempDetail(value: String): String = "حرارة: " + value.trim() + "°"

    /** The timer face: minutes and seconds, two digits each. */
    fun timerText(elapsedSeconds: Long): String {
        val minutes = elapsedSeconds / 60
        val seconds = elapsedSeconds % 60
        return minutes.toString().padStart(2, '0') + ":" + seconds.toString().padStart(2, '0')
    }
}
