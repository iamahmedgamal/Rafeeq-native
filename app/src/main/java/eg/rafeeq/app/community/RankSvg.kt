package eg.rafeeq.app.community
import eg.rafeeq.app.i18n.CommunityChrome

/** Rank ids and labels from legacy RankInsignia.jsx RANK_VISUALS (rendering never awards a rank). */
object RankVisuals {
    /**
     * Id, label and threshold come from [CommunityData.TIERS] — the list the app awards against. Written out
     * again here, a rank added there would have no insignia and a threshold changed there would not move here.
     */
    val ALL: List<Triple<String, String, Int>> = CommunityData.TIERS.map { Triple(it.id, it.label, it.min) }
    fun key(id: String?) = if (ALL.any { it.first == id }) id!! else "new"
    fun label(id: String?) = CommunityChrome.tr(ALL.first { it.first == key(id) }.second)
}

/** Tiny reader for the flat rank-*.svg files (path/circle elements, one linearGradient "m"). Pure Kotlin so it can be unit tested. */
object RankSvg {
    data class Shape(val d: String?, val cx: Double, val cy: Double, val r: Double, val fill: String?, val stroke: String?, val strokeWidth: Double, val strokeOpacity: Double, val round: Boolean)
    private val ELEM = Regex("<(path|circle)\\b([^>]*)/>")
    private val ATTR = Regex("([a-zA-Z-]+)=\"([^\"]*)\"")
    fun parse(svg: String): List<Shape> = ELEM.findAll(svg).map { m ->
        val a = ATTR.findAll(m.groupValues[2]).associate { it.groupValues[1] to it.groupValues[2] }
        Shape(a["d"], a["cx"]?.toDouble() ?: 0.0, a["cy"]?.toDouble() ?: 0.0, a["r"]?.toDouble() ?: 0.0, a["fill"], a["stroke"], a["stroke-width"]?.toDouble() ?: 1.0, a["stroke-opacity"]?.toDouble() ?: 1.0, a["stroke-linecap"] == "round")
    }.toList()
}
