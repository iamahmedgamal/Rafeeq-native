package eg.rafeeq.app.transit

import java.time.LocalDate

data class FareBand(val limit: Int, val regular: Int, val reduced: Int, val accessible: Int)
data class LineHours(val first: String, val end: String, val checked: String)

class TransitEvidence(private val root: Map<String, Any?>) {
    private fun verified(row: JMap, host: String) =
        T.strOr(row["source"]).startsWith("https://$host/") &&
            runCatching { LocalDate.parse(T.strOr(row["checkedAt"])) }.isSuccess

    private val bands by lazy {
        val fares = T.jmap(root["METRO_FARES"])
        if (fares["currency"] != "EGP" || !verified(fares, "www.cairo.gov.eg")) return@lazy emptyList<FareBand>()
        val rows = T.jmaps(fares["bands"]).mapNotNull { row ->
            fun number(k: String) = (row[k] as? Number)?.toDouble()?.takeIf {
                it > 0 && it <= 10000 && it % 1.0 == 0.0
            }?.toInt()
            FareBand(number("maxStations") ?: return@mapNotNull null,
                number("publicEgp") ?: return@mapNotNull null,
                number("reducedEgp") ?: return@mapNotNull null,
                number("accessibleEgp") ?: return@mapNotNull null)
        }
        rows.takeIf { it.size == T.jmaps(fares["bands"]).size &&
            it.map { b -> b.limit } == listOf(9, 16, 23, 39) &&
            it.all { b -> b.reduced <= b.regular && b.accessible <= b.regular } &&
            it.zipWithNext().all { (a, b) -> a.regular <= b.regular }
        }.orEmpty()
    }

    fun band(count: Int) = bands.firstOrNull { count in 1..it.limit }

    fun hours(line: String): LineHours? {
        val row = T.jmap(T.jmap(root["METRO_SERVICE"])[line])
        if (!verified(row, "www.cairometro.gov.eg")) return null
        val first = T.strOr(row["firstTrain"])
        val end = T.strOr(row["serviceEnd"])
        val clock = Regex("([01][0-9]|2[0-3]):[0-5][0-9]")
        if (!clock.matches(first) || (end != "24:00" && !clock.matches(end))) return null
        return LineHours(first, end, T.strOr(row["checkedAt"]))
    }
}
