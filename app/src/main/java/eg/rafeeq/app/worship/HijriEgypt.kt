package eg.rafeeq.app.worship

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Dar al-Ifta announced month starts for Egypt — port of web
 * src/data/hijriEgyptStarts.js + src/utils/hijriEgypt.js (Muse audit,
 * 17 Dec). Native previously named Ramadan/Eid/Arafah from the calculated
 * Umm al-Qura date alone; Egypt can differ by a day (1 Ramadan 1447:
 * Egypt 19 Feb 2026, Umm al-Qura 18 Feb). An occasion is named only when
 * an announced row settles the day; otherwise the app stays silent on the
 * occasion and says the month edge is unannounced.
 */
object HijriEgypt {
    data class Start(
        val hy: Int, val hm: Int, val start: String, val source: String,
        val sourceKind: String = "bundled", val confirmedAtMs: Long = 0L,
    )
    data class Day(val day: Int, val month: Int, val year: Int, val resolved: Boolean) {
        fun key(): String = "$day-$month-$year"
    }

    val STARTS = listOf(
        Start(1447, 9, "2026-02-19", "https://www.dar-alifta.org/ar/articles/details/11039"),
        Start(1447, 10, "2026-03-20", "https://www.dar-alifta.org/ar/articles/details/11079"),
        Start(1447, 11, "2026-04-19", "https://www.dar-alifta.org/ar/articles/details/11112"),
        Start(1447, 12, "2026-05-18", "https://www.dar-alifta.org/ar/articles/details/11149"),
        Start(1448, 1, "2026-06-16", "https://www.dar-alifta.org/ar/articles/details/11188"),
        Start(1448, 2, "2026-07-15", "https://www.dar-alifta.org/ar/articles/details/12259"),
        Start(1448, 3, "2026-08-14", "https://www.dar-alifta.org/ar/articles/details/12309"),
        Start(1448, 4, "2026-09-13", "https://www.dar-alifta.org/ar/articles/details/12415"),
        Start(1448, 5, "2026-10-12", "https://www.dar-alifta.org/ar/articles/details/12468"),
        Start(1448, 6, "2026-11-11", "https://www.dar-alifta.org/ar/articles/details/12529"),
        Start(1448, 7, "2026-12-10", "https://www.dar-alifta.org/ar/articles/details/12627"),
    )

    // Rows from the published month file (HijriMonthsSync), merged over the
    // bundled table so a month Dar al-Ifta announces reaches an installed
    // app without a release — the same file the web reads.
    @Volatile private var published: List<Start> = emptyList()

    fun setPublished(rows: List<Start>) { published = rows }

    /** One row per month: published beats bundled; manual beats announced; later confirmation wins. */
    fun mergedStarts(publishedRows: List<Start> = published): List<Start> {
        val byMonth = LinkedHashMap<Pair<Int, Int>, Start>()
        fun rank(r: Start) = when (r.sourceKind) { "manual" -> 2; "announced" -> 1; else -> 0 }
        for (row in STARTS + publishedRows) {
            val key = row.hy to row.hm
            val cur = byMonth[key]
            if (cur == null || rank(row) > rank(cur) ||
                (rank(row) == rank(cur) && row.confirmedAtMs >= cur.confirmedAtMs)) byMonth[key] = row
        }
        return byMonth.values.sortedBy { it.start }
    }

    /** Egypt's Hijri day for [dateKey], resolved only when an announced row settles it. */
    fun dayFor(dateKey: String): Day? {
        val date = runCatching { LocalDate.parse(dateKey) }.getOrNull() ?: return null
        val starts = mergedStarts()
        var best: Pair<Start, Long>? = null
        var bestLength: Long? = null
        for (row in starts) {
            val offset = ChronoUnit.DAYS.between(LocalDate.parse(row.start), date)
            if (offset < 0) continue
            val next = starts.firstOrNull {
                it.hy == (if (row.hm == 12) row.hy + 1 else row.hy) &&
                    it.hm == (if (row.hm == 12) 1 else row.hm + 1)
            }
            val length = next?.let { ChronoUnit.DAYS.between(LocalDate.parse(row.start), LocalDate.parse(it.start)) }
            val lastKnown = if (length != null) length - 1 else 28L
            if (offset > lastKnown) continue
            if (best == null || row.start > best.first.start) { best = row to offset; bestLength = length }
        }
        val (row, offset) = best ?: return null
        val day = (offset + 1).toInt()
        val certain = if (bestLength != null) day <= bestLength else day <= 29
        return Day(day, row.hm, row.hy, certain)
    }

    /** Month-edge windows where a one-day disagreement matters (web isUnsettledBoundary). */
    fun isUnsettledBoundary(hijri: String): Boolean {
        val parts = hijri.split("-").map { it.toIntOrNull() ?: return false }
        val d = parts.getOrElse(0) { 0 }; val m = parts.getOrElse(1) { 0 }
        return when (m) {
            8 -> d >= 29
            9 -> d >= 28
            12 -> d in 8..11
            else -> false
        }
    }
}
