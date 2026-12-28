package eg.rafeeq.trains

/**
 * ENR station catalogue — the 39 stations the official booking engine knows.
 *
 * Source: read from the official booking API on 8 December 2026
 * (GET https://obs.enr.gov.eg/api/v1/serviceTripPoints/stations?type=0&prefix=enr&project=enr),
 * copied from `~/workspace/rafeeq-phase1/src/data/enrStations.js`. Ids are copied
 * character-for-character; they are 18-digit strings and must NEVER be parsed as
 * numbers (JSON doubles round them — LUXOR's rounded value collides with IDFU and ISNA).
 *
 * A stop outside this list has no id, so the live seat check cannot ask about it
 * and the screen must offer the official booking link instead ([SeatAvailability.UnlinkedStation]).
 *
 * «صعيد مصر» (UPPER EGYPT, id 985257658148595469, code 40020) IS a boarding
 * station: the Upper Egypt station at Bashteel, known as «محطة بشتيل الجديدة»,
 * and ENR's booking engine sells it as a from/to point (corrected on the web
 * in src/data/enrStations.js, commit eb50306; mirrored here). The separate
 * «بشتيل» stop ENR files under another id is not sold, so «بشتيل» and
 * «بشتيل الجديدة» resolve to «صعيد مصر» through the aliases below.
 *
 * Coordinates: the flagged stations below (the number the app shows is counted from this list at render time,
 * never typed). As of the last verification, 25 of the 39 have verified coordinates — 18 from the React
 * tree's nearest-station list (`data/transit.js` TRAIN_STATIONS, 22 major
 * stations) and 7 verified against OpenStreetMap on 2026-12-11 (node/way ids
 * inline below; full report in transport-trains/COORDINATES.md).
 * The other 14 stations have `hasVerifiedCoordinates = false`: no map pin, no
 * GPS distance, and the trip tracker falls back to schedule progress for them.
 * The screen still offers Maps directions for them by station-name search —
 * a search query, never a claimed pin. Edfu and Birkat el-Saba are
 * station-labelled in public listings but with suspect precision, so they
 * stay unverified until an OSM node check (Overpass/Nominatim).
 * Do NOT fill the missing 14 from memory — verify each against OpenStreetMap
 * and flip the flag per station (see TRAINS_PLAN.md §6).
 * Note also: Ismailia, Suez and Marsa Matrouh appear in the React nearest list
 * but are NOT in this catalogue — the booking site does not offer them
 * (verified in the React tree 2026-12-09: `used_in_obs=0`), so they cannot be
 * a from/to for a live board.
 */

/** Arabic display names the app shows (ENR's own spellings differ: final ه for ة). */
object EnrArabicNames {
    private val display = mapOf(
        "القاهره" to "القاهرة",
        "الاسكندريه" to "الإسكندرية",
        "المنصوره" to "المنصورة",
        "الجيزه" to "الجيزة",
        "المراغه" to "المراغة",
        "كلابشه" to "كلابشة",
        "اسوان" to "أسوان",
        "اسيوط" to "أسيوط",
        "الاقصر" to "الأقصر",
        // Review of the 39 names, one by one, 20 Dec: two end in ه in ENR's own list and take a ة. The hamza
        // spellings of the other stations (أبوتشت، إدفو، إسنا، إيتاي البارود، كوم أمبو) live in HamzaFix, which is
        // the one dictionary for place names - a second list here would be a second source of truth.
        "بركه السبع" to "بركة السبع",
        "منيه القمح" to "منية القمح",
    )
    fun displayName(enrAr: String): String = display[enrAr] ?: enrAr
}

object EnrStations {

    /** The 39 bookable stations, in the order ENR's API returned them. */
    val ALL: List<EnrStation> = listOf(
        EnrStation(ar = "ابوتشت", en = "ABU TISHT", id = "606535391364776023", code = "44311"),
        EnrStation(ar = "ادفو", en = "IDFU", id = "606535391914229854", code = "45374"),
        EnrStation(ar = "اسنا", en = "ISNA", id = "606535391914229842", code = "45169",
            hasVerifiedCoordinates = true, latitude = 25.31003, longitude = 32.57084), // OSM node 1049859125
        EnrStation(ar = "اسوان", en = "ASWAN", id = "606535392467877956", code = "45829",
            hasVerifiedCoordinates = true, latitude = 24.0928, longitude = 32.9011),
        EnrStation(ar = "اسيوط", en = "ASYUT", id = "606535391364775989", code = "42671",
            hasVerifiedCoordinates = true, latitude = 27.1811, longitude = 31.1869),
        EnrStation(ar = "الاسكندريه", en = "ALEXANDRIA", id = "606535384603557938", code = "5818",
            hasVerifiedCoordinates = true, latitude = 31.1928, longitude = 29.9061),
        EnrStation(ar = "الاقصر", en = "LUXOR", id = "606535391914229829", code = "44919",
            hasVerifiedCoordinates = true, latitude = 25.6967, longitude = 32.6446),
        EnrStation(ar = "البلينا", en = "EL-BALYANA", id = "606535391364776019", code = "44259",
            hasVerifiedCoordinates = true, latitude = 26.23482, longitude = 31.99722), // OSM railway=station via Mapcarta 13068546
        EnrStation(ar = "الجيزه", en = "EL-GIZA", id = "606535390282645575", code = "40075",
            hasVerifiedCoordinates = true, latitude = 30.0102, longitude = 31.2075),
        EnrStation(ar = "الزقازيق", en = "EL-ZQAZYQ", id = "606535386352582723", code = "16253",
            hasVerifiedCoordinates = true, latitude = 30.5844, longitude = 31.5036),
        EnrStation(ar = "القاهره", en = "CAIRO", id = "606534187276566625", code = "108",
            hasVerifiedCoordinates = true, latitude = 30.0632, longitude = 31.2468),
        EnrStation(ar = "المراغه", en = "EL-MARAGHA", id = "606535391364776004", code = "43438"),
        EnrStation(ar = "المنصوره", en = "EL-MNSOURA", id = "606535388638478397", code = "27401",
            hasVerifiedCoordinates = true, latitude = 31.0419, longitude = 31.3833),
        EnrStation(ar = "المنيا", en = "EL-MINIA", id = "606535390819516493", code = "41912",
            hasVerifiedCoordinates = true, latitude = 28.0961, longitude = 30.7547),
        EnrStation(ar = "ايتاي البارود", en = "ITAI EL-BARUD", id = "606535383991189587", code = "5470"),
        EnrStation(ar = "بركه السبع", en = "BIRKAT EL-SABA", id = "606535383991189578", code = "5274"),
        EnrStation(ar = "بنها", en = "BANHA", id = "606535383991189573", code = "5194",
            hasVerifiedCoordinates = true, latitude = 30.4591, longitude = 31.1786),
        EnrStation(ar = "بني سويف", en = "BENI SUEF", id = "606535390819516470", code = "41225",
            hasVerifiedCoordinates = true, latitude = 29.0731, longitude = 31.0978),
        EnrStation(ar = "بني مزار", en = "BANI MAZAR", id = "606535390819516484", code = "41645"),
        EnrStation(ar = "بورسعيد", en = "PORT SAID", id = "606535386352582751", code = "16879",
            hasVerifiedCoordinates = true, latitude = 31.2589, longitude = 32.2889),
        EnrStation(ar = "جرجا", en = "GIRGA", id = "606535391364776015", code = "44160"),
        EnrStation(ar = "دراو", en = "DARAW", id = "606535392467877946", code = "45678"),
        EnrStation(ar = "دمنهور", en = "DAMNHOUR", id = "606535383991189592", code = "5578",
            hasVerifiedCoordinates = true, latitude = 31.0364, longitude = 30.4686),
        EnrStation(ar = "دمياط", en = "DAMIETTA", id = "606535388638478418", code = "27858",
            hasVerifiedCoordinates = true, latitude = 31.4167, longitude = 31.8133),
        EnrStation(ar = "سوهاج", en = "SOHAG", id = "606535391364776008", code = "43554",
            hasVerifiedCoordinates = true, latitude = 26.5572, longitude = 31.6956),
        EnrStation(ar = "سيدي جابر", en = "SIDI GABER", id = "606535383991189602", code = "5774",
            hasVerifiedCoordinates = true, latitude = 31.2189, longitude = 29.9422),
        EnrStation(ar = "صعيد مصر", en = "UPPER EGYPT", id = "985257658148595469", code = "40020"),
        EnrStation(ar = "طما", en = "TEMA", id = "606535391364775997", code = "43223"),
        EnrStation(ar = "طنطا", en = "TANTA", id = "606535383991189582", code = "5354",
            hasVerifiedCoordinates = true, latitude = 30.7828, longitude = 30.9961),
        EnrStation(ar = "طهطا", en = "TAHTA", id = "606535391364776001", code = "43349",
            hasVerifiedCoordinates = true, latitude = 26.76763, longitude = 31.5064), // OSM node 4743115121 (station ticket office)
        EnrStation(ar = "قنا", en = "QENA", id = "606535391914229815", code = "44704",
            hasVerifiedCoordinates = true, latitude = 26.1581, longitude = 32.7189),
        EnrStation(ar = "قوص", en = "QUS", id = "606535391914229822", code = "44848",
            hasVerifiedCoordinates = true, latitude = 25.91536, longitude = 32.75857), // OSM node 1540484292
        EnrStation(ar = "قويسنا", en = "QUESNA", id = "606535383991189575", code = "5238"),
        EnrStation(ar = "كفر الزيات", en = "KAFR EL-ZAIAT", id = "606535383991189585", code = "5416"),
        EnrStation(ar = "كلابشه", en = "KLABSHA", id = "606535392467877941", code = "45561",
            hasVerifiedCoordinates = true, latitude = 24.62376, longitude = 32.94969), // OSM way 1062121430 (station building)
        EnrStation(ar = "كوم امبو", en = "KOM OMBO", id = "606535392467877944", code = "45641",
            hasVerifiedCoordinates = true, latitude = 24.47666, longitude = 32.94702), // OSM node 4621666790
        EnrStation(ar = "ملوي", en = "MALLAWI", id = "606535390819516502", code = "42224"),
        EnrStation(ar = "منيه القمح", en = "MNYH ALQMH", id = "606535386352582719", code = "16137",
            hasVerifiedCoordinates = true, latitude = 30.51468, longitude = 31.34161), // OSM node 1086218676
        EnrStation(ar = "نجع حمادي", en = "NAG HAMMADI", id = "606535391364776027", code = "44437"),
    )

    /**
     * The two numbers the sources sentences show, derived here and never typed: the sentence moves with the
     * catalogue, so a station that gains or loses a verified pin changes it in the same commit.
     *
     * The count asks for the coordinates themselves, not the flag alone. A flag set without a lat/lng would let the
     * screen claim a pin that does not exist — the same untruth as a typed number — and
     * [EnrStationsCoordinatesTest] refuses it.
     */
    val WITH_COORDINATES: Int
        get() = ALL.count { it.hasVerifiedCoordinates && it.latitude != null && it.longitude != null }

    /** Every station the booking engine knows. */
    val TOTAL: Int get() = ALL.size

    private val aliases = mapOf(
        "رمسيس" to "القاهره",
        "مصر" to "القاهره",
        "محطة مصر" to "القاهره",
        // Bashteel is the Upper Egypt station; keys are in normalised form
        // (ة → ه) because findByName looks aliases up after normalise().
        "بشتيل" to "صعيد مصر",
        "بشتيل الجديده" to "صعيد مصر",
    )

    /** ENR's own spelling normalisation, ported from `enrStationId()` in the React tree. */
    fun normalise(value: String): String = value
        .replace(Regex("[ً-ٰٟـ]"), "")
        .replace(Regex("[أإآٱ]"), "ا")
        .replace("ى", "ي")
        .replace("ة", "ه")
        .replace("ؤ", "و")
        .replace("ئ", "ي")
        .replace("ء", "")
        .replace(Regex("[٠-٩۰-۹]")) { (it.value[0].code - if (it.value[0] < '۰') 0x660 else 0x6f0).toString() }
        .replace(Regex("\\s+"), " ")
        .trim()

    private val byKey: Map<String, EnrStation> = ALL.flatMap { s ->
        listOf(normalise(s.ar) to s, normalise(s.en) to s)
    }.toMap()

    private fun wordsOf(value: String): List<String> =
        value.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    /**
     * Resolve a user-typed or deep-linked station name to a bookable station.
     * Whole-word runs only: «شبين القناطر» is not «قنا», so a key that only shows
     * up inside a longer word is no match. Returns null when nothing matches —
     * the caller must then show "station unknown" and leave the route alone,
     * never answer for a different station.
     */
    fun findByName(name: String): EnrStation? {
        val cleaned = normalise(name.replace(Regex("\\s*[(\\[].*?[)\\]]\\s*"), " "))
        if (cleaned.isEmpty()) return null
        byKey[cleaned]?.let { return it }
        aliases[cleaned]?.let { byKey[normalise(it)] }?.let { return it }
        val words = wordsOf(cleaned)
        var best: Pair<String, EnrStation>? = null
        for ((key, station) in byKey) {
            val wanted = wordsOf(key)
            if (wanted.isEmpty() || wanted.size > words.size) continue
            val carries = (0..words.size - wanted.size).any { start ->
                wanted.indices.all { i -> words[start + i] == wanted[i] }
            }
            if (carries && (best == null || key.length > best.first.length)) best = key to station
        }
        return best?.second
    }

    fun findById(id: String): EnrStation? = ALL.firstOrNull { it.id == id }

    /**
     * Space-insensitive search key: «أبو تشت» and the catalogue's «ابوتشت»
     * must meet, so spaces are dropped after [normalise] has folded hamzas,
     * ة/ه and ي/ى. Lower-cased so the English names compare the same way.
     */
    fun searchKey(value: String): String = normalise(value).replace(" ", "").lowercase()

    /**
     * Station-picker search over the bookable stations only (service points
     * are classified out, never offered). An exact [findByName] hit leads,
     * then normalised contains on the Arabic and English names — so
     * «أبو تشت», «إدفو» and «إسنا» all find ابوتشت / ادفو / اسنا.
     */
    fun search(query: String): List<EnrStation> {
        val bookable = ALL.filterNot { isEnrServicePoint(it) }
        if (query.isBlank()) return bookable
        val key = searchKey(query)
        val contains = bookable.filter {
            searchKey(it.ar).contains(key) || searchKey(it.en).contains(key)
        }
        return (listOfNotNull(findByName(query)) + contains).distinct()
    }

    /**
     * Search suggestions for a place field (main, 24 Dec): the same local catalogue, nothing else - no outside
     * source, no remembered history, nothing written down. Two letters minimum, six at most, the names that
     * begin with what was typed before the ones that merely contain it. An empty list means the list is not
     * shown at all, so the field never says «no results» over the keyboard.
     */
    fun suggest(query: String, limit: Int = 6): List<EnrStation> {
        val key = searchKey(query)
        if (key.length < 2) return emptyList()
        val matches = search(query)
        val prefix = matches.filter { searchKey(it.ar).startsWith(key) || searchKey(it.en).startsWith(key) }
        val rest = matches.filterNot { it in prefix }
        return (prefix + rest).take(limit)
    }

    // Mirror of web isEnrServicePoint: ticket/subscription/collecting offices are
    // classified, never deleted, and never offered as a boarding station.
    private val SERVICE_POINT_AR = Regex("مكتب|مكاتب|اشتراكات|متحصلات|تذاكر")
    private val SERVICE_POINT_EN = Regex("\\b(offices?\\d*|subscription|TOM)\\b", RegexOption.IGNORE_CASE)
    fun isEnrServicePoint(station: EnrStation): Boolean =
        SERVICE_POINT_AR.containsMatchIn(station.ar) || SERVICE_POINT_EN.containsMatchIn(station.en)

    /** ENR class codes in the order a passenger reads them. */
    val CLASS_ORDER: List<String> = listOf("PRIMUM VIP", "AC 1", "AC 2", "AC 3", "GA 2")

    /**
     * Class names copied verbatim from ENR's own `localizationMap.ar` on the coach class the booking API returns -
     * no translation of ours. GA 2 is «ثالثة تهوية» in the source (checked 2026-12-20 on a live Cairo-Alexandria
     * answer); calling it «درجة تانية عادية» put a wrong class name over a correct price, and a rider comparing
     * classes read the wrong one. PRIMUM VIP keeps ENR's own «PRI VIP» for the same reason.
     */
    val CLASS_AR: Map<String, String> = mapOf(
        "PRIMUM VIP" to "PRI VIP",
        "AC 1" to "أولى مكيفة",
        "AC 2" to "ثانية مكيفة",
        "AC 3" to "ثالثة مكيفة",
        "GA 2" to "ثالثة تهوية",
    )

    fun classAr(code: String): String = CLASS_AR[code] ?: code

    fun classAr(row: TrainClassAvailability): String = row.sourceClassAr?.takeIf { it.isNotBlank() } ?: classAr(row.code)
}
