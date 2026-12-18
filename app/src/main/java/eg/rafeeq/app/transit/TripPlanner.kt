package eg.rafeeq.app.transit

/**
 * Trip planner (Ahmed, 17 Dec 2026): «عايز أروح سوهاج» — one destination and a
 * desired time, and every option the bundled data already knows side by side:
 * trains, intercity coaches by company, microbus stands, and the metro when
 * both ends are metro stations. Port of web src/utils/tripPlanner.js; the two
 * must agree. Nothing here invents a time or a price: a train row shows its
 * recorded departure/arrival/price exactly as sourced (with its sample day),
 * a coach row shows the company's own schedule and fare text as published,
 * and a microbus stand shows no fare at all — microbus fares are never
 * displayed in Rafeeq. A mode with no recorded option returns an empty list
 * and the screen says so plainly.
 *
 * i18n-exempt: matching-data — norm()'s Regexes, CITY_GROUPS and the place
 * names in aliasSet() match recorded route/station data as spelled there;
 * input vocabulary, not UI copy. Never wrap them in tr() or count them as
 * untranslated strings: a translated place name matches nothing in the data.
 * Guard: scripts/pre-push-check.py section 6.
 */
object TripPlanner {

    data class TrainRow(val row: JMap, val boardAt: String, val alightAt: String,
                        val depAt: Int?, val nextAfterDesired: Boolean,
                        val boardIsOrigin: Boolean = true, val alightIsTerminus: Boolean = true)
    data class MicrobusRow(val hub: String, val city: String, val routes: List<String>, val unofficial: Boolean)
    data class Plan(val trains: List<TrainRow>, val coaches: List<JMap>,
                    val microbus: List<MicrobusRow>, val metroFrom: String?, val metroTo: String?)

    private fun norm(s: String?): String = (s ?: "")
        .replace(Regex("[ً-ٰٟ]"), "")
        .replace(Regex("[إأآا]"), "ا").replace('ة', 'ه').replace('ى', 'ي')
        .replace('ؤ', 'و').replace('ئ', 'ي')
        .replace(Regex("\\([^)]*\\)"), " ")
        .replace(Regex("محطه|محطة|موقف|مدينه|مدينة"), " ")
        .replace(Regex("\\s+"), " ").trim()

    // One endpoint of a recorded route can name several places («أسيوط / سوهاج»).
    // A parenthetical qualifies the place («القاهرة (عبد المنعم رياض / التحرير)»)
    // and is stripped BEFORE splitting — splitting first tore that endpoint into
    // «القاهرة (عبد المنعم رياض» + «التحرير)», so asking for القاهرة missed every
    // such coach row and the places list offered the torn fragments.
    private fun endpoints(s: String?): List<String> =
        (s ?: "").replace(Regex("\\([^)]*\\)"), " ").split('/', '،').map { it.trim() }.filter { it.isNotEmpty() }

    // Boarding stations of one city are recorded under their own names: a
    // person asking for القاهرة boards at رمسيس or بشتيل, الإسكندرية at سيدي
    // جابر. The widening is directional — asking for بشتيل must never return
    // رمسيس trains, nor سيدي جابر محطة مصر trains. رمسيس/الشهداء/القاهرة are
    // one recorded place (ENR writes «القاهرة (رمسيس)»); بشتيل is صعيد مصر.
    private val CITY_GROUPS = listOf(
        listOf("القاهرة", "رمسيس", "بشتيل", "صعيد مصر", "الشهداء"),
        listOf("الإسكندرية", "سيدي جابر")
    )

    private fun aliasSet(name: String?): List<String> {
        // A parenthetical names the specific station («القاهرة (رمسيس)» is
        // Ramses, not the whole city): it must never widen to بشتيل. A
        // qualified place with no known station inside («الإسكندرية (سموحة)»)
        // matches its own city name only, without city-to-stations widening.
        val paren = Regex("\\(([^)]*)\\)").find(name ?: "")
        if (paren != null) {
            return when (norm(paren.groupValues[1])) {
                norm("رمسيس"), norm("الشهداء") -> listOf("القاهرة", "رمسيس", "الشهداء").map { norm(it) }
                norm("بشتيل"), norm("صعيد مصر") -> listOf("بشتيل", "صعيد مصر").map { norm(it) }
                norm("سيدي جابر") -> listOf(norm("سيدي جابر"))
                else -> listOf(norm(name))
            }
        }
        return when (norm(name)) {
            norm("القاهرة") -> CITY_GROUPS[0].map { norm(it) }
            norm("رمسيس"), norm("الشهداء") -> listOf("القاهرة", "رمسيس", "الشهداء").map { norm(it) }
            norm("بشتيل"), norm("صعيد مصر") -> listOf("بشتيل", "صعيد مصر").map { norm(it) }
            norm("الإسكندرية") -> CITY_GROUPS[1].map { norm(it) }
            else -> listOf(norm(name))
        }
    }

    private fun sameCity(a: String, b: String): Boolean = CITY_GROUPS.any { g ->
        val set = g.map { norm(it) }
        norm(a) in set && norm(b) in set
    }

    fun placeMatches(recorded: String?, wanted: String?): Boolean {
        val wantedSet = aliasSet(wanted)
        if (wantedSet.first().isEmpty()) return false
        // Exact endpoint only: prefix matching made «المنيا الجديدة» return
        // «المنيا» trains and «القاهرة» return «القاهرة الجديدة» coaches.
        return endpoints(recorded).any { norm(it) in wantedSet }
    }

    // A microbus route names its destination inside a phrase («الإسكندرية
    // والبحيرة»): match whole named places, never a substring — «قنا»
    // inside «القناطر» is not a route to Qena.
    private fun routeMatches(route: String, wanted: String): Boolean {
        val w = norm(wanted)
        if (w.isEmpty()) return false
        return route.split('/', '،', '-', '–').any { seg ->
            val s = norm(seg)
            s == w || s.startsWith("$w و") || s.endsWith(" و$w") || s.contains(" و$w و")
        }
    }

    /** «07:00 م» / «12:45 ص» / «23:55» → minutes after midnight, null when unconfirmed. Never guessed. */
    fun depMinutes(text: String?): Int? {
        val m = Regex("(\\d{1,2}):(\\d{2})\\s*(ص|م)?").find(text ?: "") ?: return null
        // An impossible clock reading is unconfirmed, never repaired by guessing.
        val hour = m.groupValues[1].toInt()
        if (m.groupValues[2].toInt() > 59 || (if (m.groupValues[3].isNotEmpty()) hour < 1 || hour > 12 else hour > 23)) return null
        var h = hour % 24
        if (m.groupValues[3] == "م" && h < 12) h += 12
        if (m.groupValues[3] == "ص" && h == 12) h = 0
        return h * 60 + m.groupValues[2].toInt()
    }

    /** Every place the planner can be asked about, derived from the data itself. */
    fun plannerPlaces(repo: TransitRepo): List<String> {
        val seen = LinkedHashMap<String, String>()
        fun add(name: String?) {
            val v = (name ?: "").trim()
            if (v.isEmpty()) return
            val key = norm(v)
            if (key.isNotEmpty() && key !in seen) seen[key] = v
        }
        for (t in repo.trains) for (s in T.jstrings(t["stops"])) add(s)
        for (c in repo.intercity) {
            endpoints(T.strOr(c["from"])).forEach { add(it) }
            endpoints(T.strOr(c["to"])).forEach { add(it) }
        }
        for (h in repo.microbusHubs) add(T.strOr(h["city"]))
        for (s in repo.metroStations) add(T.strOr(s["name"]))
        return seen.values.sorted()
    }

    fun plan(repo: TransitRepo, from: String, to: String, atMinutes: Int? = null): Plan {
        val empty = Plan(emptyList(), emptyList(), emptyList(), null, null)
        if (norm(from).isEmpty() || norm(to).isEmpty() || norm(from) == norm(to) || sameCity(from, to)) return empty

        // Trains whose recorded stops pass the boarding place before the destination.
        val raw = ArrayList<TrainRow>()
        for (t in repo.trains) {
            val stops = T.jstrings(t["stops"])
            val i = stops.indexOfFirst { placeMatches(it, from) }
            if (i < 0) continue
            val j = stops.withIndex().firstOrNull { (k, s) -> k > i && placeMatches(s, to) }?.index ?: continue
            // The recorded stops can start mid-line (1902 VIP: line «القاهرة ←
            // أسوان» but stops begin at الجيزة): the departure time is then the
            // line origin's, not the boarding station's, and must be labelled
            // as such. The line's own endpoint names decide, not the stops ends.
            val lineParts = T.strOr(t["line"]).split('←').map { it.trim() }.filter { it.isNotEmpty() }
            fun isLineEnd(part: String?, stop: String): Boolean {
                if (part.isNullOrEmpty()) return true
                val paren = Regex("\\(([^)]*)\\)").find(part)?.groupValues?.get(1)
                return placeMatches(part, stop) || norm(paren) == norm(stop)
            }
            raw.add(TrainRow(t, stops[i], stops[j], depMinutes(T.strOr(t["dep"])), false,
                i == 0 && isLineEnd(lineParts.firstOrNull(), stops[i]),
                j == stops.lastIndex && isLineEnd(lineParts.lastOrNull(), stops[j])))
        }
        // Desired time first: departures at/after it lead, earlier ones follow,
        // unconfirmed times last — a reading aid, not a promise.
        fun rank(r: TrainRow) = when {
            r.depAt == null -> 2
            atMinutes != null && r.depAt < atMinutes -> 1
            else -> 0
        }
        val sorted = raw.sortedWith(compareBy<TrainRow> { rank(it) }.thenBy { it.depAt ?: 9999 })
        val nextIdx = if (atMinutes == null) -1
            else sorted.indexOfFirst { it.boardIsOrigin && it.depAt != null && it.depAt >= atMinutes }
        val trains = sorted.mapIndexed { idx, r -> if (idx == nextIdx) r.copy(nextAfterDesired = true) else r }

        // Intercity coaches in the asked direction only; a reverse-only route
        // is not silently flipped.
        val coaches = repo.intercity.filter {
            placeMatches(T.strOr(it["from"]), from) && placeMatches(T.strOr(it["to"]), to)
        }

        // Microbus stands in the boarding city whose recorded routes name the
        // destination. Route names only — never a fare.
        val microbus = ArrayList<MicrobusRow>()
        for (h in repo.microbusHubs) {
            if (!placeMatches(T.strOr(h["city"]), from)) continue
            val routes = T.jstrings(h["routes"]).filter { routeMatches(it, to) }
            if (routes.isNotEmpty()) microbus.add(
                MicrobusRow(T.strOr(h["hub"]), T.strOr(h["city"]), routes, T.strOr(h["sourceTier"]) != "official")
            )
        }

        // Metro only when both ends are real metro stations in the data.
        val metroFrom = repo.metroStations.firstOrNull { placeMatches(T.strOr(it["name"]), from) }
            ?.let { T.strOr(it["name"]) }
        val metroTo = repo.metroStations.firstOrNull { placeMatches(T.strOr(it["name"]), to) }
            ?.let { T.strOr(it["name"]) }
        val metro = if (metroFrom != null && metroTo != null && metroFrom != metroTo)
            metroFrom to metroTo else null

        return Plan(trains, coaches, microbus, metro?.first, metro?.second)
    }
}
