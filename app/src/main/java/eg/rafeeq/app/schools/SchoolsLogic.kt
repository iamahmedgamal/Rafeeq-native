package eg.rafeeq.app.schools

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/**
 * Lane F — Schools directory logic, ported from the legacy 2.10.53 sources:
 * `utils/catalogBrowse.js` (catalogSearchKey, schoolSearchKey, schoolRegion, mergeSchoolDirectory),
 * `utils/placeStatus.js` (getGovernorate), `utils/schoolFees.js` (schoolStages),
 * `utils/schoolSourceRead.js` (cache payloads, page merge) and the filter/paging chain inline in
 * `components/Schools.jsx:197-215`.
 *
 * Pure: no storage, no network, no Compose. The screen and the source live above this file.
 */
object SchoolsLogic {

    const val PAGE_SIZE = 25
    const val CACHE_KEY = "rfq_schools_sync_cache_v1"
    const val MANAGED_LIMIT = 100
    const val SOURCE_TIMEOUT_MS = 12_000L

    /** A directory row. `stages` is the legacy array; `stage` is the single-stage shorthand some rows carry. */
    data class School(
        val id: String,
        val name: String,
        val type: String = "",
        val area: String = "",
        val address: String = "",
        val fees: String = "",
        val phone: String = "",
        val gov: String = "",
        val stages: List<String> = emptyList(),
        val areaAliases: List<String> = emptyList(),
        val lat: Double? = null,
        val lng: Double? = null
    ) {
        /** Computed once per row: filtering 1,287 rows re-ran the regex scrub on every keystroke/recomposition. */
        internal val searchKey: String by lazy { schoolSearchKey(this).replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي').replace("ء", "") }
    }

    // ---- text keys -------------------------------------------------------

    /**
     * catalogBrowse.js:3-10 — NFKC, lower-case, strip harakat/tatweel, unify alef and ya,
     * Arabic-Indic digits to western, collapse whitespace.
     */
    fun catalogSearchKey(value: String?): String {
        var text = Normalizer.normalize(value ?: "", Normalizer.Form.NFKC).lowercase()
        val stripped = StringBuilder()
        for (ch in text) {
            when {
                ch in '\u064B'..'\u065F' || ch == '\u0670' || ch == '\u0640' -> {}
                ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ' -> stripped.append('ا')
                ch == 'ى' -> stripped.append('ي')
                ch in '٠'..'٩' -> stripped.append(('0' + (ch - '٠')))
                ch in '۰'..'۹' -> stripped.append(('0' + (ch - '۰')))
                else -> stripped.append(ch)
            }
        }
        text = stripped.toString()
        return text.replace(Regex("\\s+"), " ").trim()
    }

    /** catalogBrowse.js:31-36 — the address road scrub keeps a city search from matching road names. */
    fun schoolSearchKey(school: School): String {
        val joined = listOf(school.name, school.gov, school.area, school.address, school.type)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return catalogSearchKey(joined)
            .replace(Regex("طريق(?:\\s+[^\\s،,\\-–/]+){0,2}\\s*[/\\-–]?\\s*(?:ال)?اسكندري[ةه]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    // ---- type / area / counting -----------------------------------------

    val TYPE_ALIAS = mapOf(
        "مدارس التكنولوجيا التطبيقية" to "التكنولوجيا التطبيقية",
        "إنترناشونال (أمريكي/بريطاني)" to "إنترناشونال",
        "مدارس خاصة لغات" to "لغات / خاص"
    )

    fun typeKey(type: String?): String {
        val t = type ?: return ""
        return TYPE_ALIAS[t] ?: t
    }

    /**
     * The fixed type chips as (key the filter compares, label shown). All three labels are aliases, so a chip
     * that hands its own label to the filter matches nothing; the screen reads the key from here instead.
     */
    fun typeChips(labels: List<String>): List<Pair<String, String>> = labels.map { typeKey(it) to it }

    val AREA_ALIAS = mapOf(
        "التجمع الخامس" to "القاهرة · التجمع الخامس",
        "القاهرة الجديدة / التجمع الخامس" to "القاهرة · التجمع الخامس",
        "القاهرة الجديدة / التجمع الثالث" to "القاهرة · التجمع التالت",
        "التجمع الأول / البنفسج" to "القاهرة · التجمع الأول",
        "المعادي" to "القاهرة · المعادي",
        "المعادي / دجلة" to "القاهرة · المعادي",
        "المعادي الجديدة / زهراء المعادي" to "القاهرة · زهراء المعادي",
        "المريوطية / الهرم" to "الجيزة · المريوطية",
        "الأندلس (القاهرة الجديدة)" to "القاهرة · القاهرة الجديدة",
        "الياسمين (القاهرة الجديدة)" to "القاهرة · القاهرة الجديدة",
        "القاهرة · وسط القاهرة" to "القاهرة · وسط البلد",
        "الجيزة · حدائق أكتوبر" to "الجيزة · 6 أكتوبر"
    )

    fun areaKey(area: String?): String {
        val a = area ?: return ""
        return AREA_ALIAS[a] ?: a
    }

    /** Schools.jsx:44 — Arabic counting: 1 مدرسة، 2 مدرستين، 3-10 مدارس، 11+ مدرسة. */
    fun schoolUnit(n: Int): String = when {
        n == 2 -> "مدرستين"
        n in 3..10 -> "مدارس"
        else -> "مدرسة"
    }

    // ---- region ----------------------------------------------------------

    /** placeStatus.js:33-41 */
    fun governorate(name: String?): String {
        val s = name ?: ""
        return when {
            Regex("(أكتوبر|زايد|الشيخ زايد|الجيزة|الدقي|العجوزة|فيصل|الهرم|بولاق الدكرور|حدائق الأهرام|العمرانية|البكاري|داندي|مول العرب|مول مصر|دولفين)").containsMatchIn(s) -> "الجيزة و6 أكتوبر"
            Regex("(الإسكندرية|المنتزه|محرم بك|سموحة|تيفولي|برج العرب|جرين بلازا|حي غرب)").containsMatchIn(s) -> "الإسكندرية"
            Regex("(القاهرة|التحرير|العباسية|مدينة نصر|المعادي|التجمع|حلوان|شبرا|الساحل|النزهة|رمسيس|مصر الجديدة|السيدة زينب|المقطم|العبور|الفجالة|عين شمس|قصر العيني|سيتي ستارز|كايرو فيستيفال)").containsMatchIn(s) -> "القاهرة"
            Regex("(المنصورة|الدقهلية|طنطا|الغربية|الزقازيق|الشرقية|بنها|القليوبية|شبين الكوم|المنوفية|دمنهور|البحيرة|كفر الشيخ|الإسماعيلية|بورسعيد|السويس|دمياط)").containsMatchIn(s) -> "الدلتا والقناة"
            Regex("(أسيوط|سوهاج|المنيا|أسوان|قنا|بني سويف|الفيوم|الأقصر)").containsMatchIn(s) -> "الصعيد"
            else -> "أخرى"
        }
    }

    /** catalogBrowse.js:18-29 */
    fun schoolRegion(school: School): String {
        val explicit = governorate(school.gov)
        val text = "${school.area} ${school.address} ${school.name}"
        val region = if (explicit == "أخرى") governorate(text) else explicit
        if (region != "أخرى") return region
        if (Regex("(سيناء|العريش|شرم الشيخ|طور سيناء|دهب|البحر الأحمر|الغردقة|سفاجا)").containsMatchIn(text)) return "سيناء والبحر الأحمر"
        if (Regex("(مطروح|العلمين|الضبعة|سيوة|الوادي الجديد|الخارجة|الداخلة)").containsMatchIn(text)) return "مطروح والوادي الجديد"
        return "أخرى"
    }

    val REGIONS = listOf(
        "الكل", "القاهرة", "الجيزة و6 أكتوبر", "الإسكندرية", "الدلتا والقناة", "الصعيد",
        "سيناء والبحر الأحمر", "مطروح والوادي الجديد", "أخرى"
    )

    val STAGE_ORDER = listOf("الحضانة", "التمهيدي", "الابتدائي", "الإعدادي", "الثانوي")

    val ALL = "الكل"

    private val arabic: Collator = Collator.getInstance(Locale("ar")).apply { strength = Collator.PRIMARY }

    fun sortedArabic(values: Collection<String>): List<String> = values.sortedWith { a, b -> arabic.compare(a, b) }

    // ---- filter chain (Schools.jsx:197-215) ------------------------------

    /**
     * AND across type, region, area, stage and query. The query is matched against the school search
     * key, so it hits name, area and address the same way legacy does.
     */
    fun filter(
        rows: List<School>,
        type: String = ALL,
        region: String = ALL,
        area: String = ALL,
        stage: String = ALL,
        query: String = ""
    ): List<School> {
        // Same folding the home search uses (ة/ه, ؤ/و, ئ/ي, ء dropped) and
        // every typed word must match, in any order: «مدرسه النصر» and
        // «النصر مدرسة» both missed before (exact-phrase contains, ة kept).
        fun fold(v: String) = catalogSearchKey(v)
            .replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي').replace("ء", "")
        val words = fold(query).split(" ").filter { it.isNotEmpty() }
        return rows.filter { s ->
            (type == ALL || typeKey(s.type) == type) &&
                (region == ALL || schoolRegion(s) == region) &&
                (area == ALL || areaKey(s.area) == area) &&
                (stage == ALL || s.stages.contains(stage)) &&
                (words.isEmpty() || words.all { s.searchKey.contains(it) })
        }
    }

    /** Any filter change resets paging to the first page; this is the one place that decides it. */
    fun page(rows: List<School>, visibleCount: Int = PAGE_SIZE): List<School> =
        rows.take(visibleCount.coerceAtLeast(0))

    fun nextVisibleCount(current: Int): Int = current + PAGE_SIZE

    fun hasMore(rows: List<School>, visibleCount: Int): Boolean = rows.size > visibleCount

    fun remaining(rows: List<School>, visibleCount: Int): Int = (rows.size - visibleCount).coerceAtLeast(0)

    /** Options come only from rows that match the other active filters, so no option leads to an empty list. */
    fun typeOptions(rows: List<School>, region: String = ALL, area: String = ALL, stage: String = ALL, selected: String = ALL): List<String> {
        val set = sortedSetOf<String>()
        for (s in rows) {
            if (s.type.isBlank()) continue
            if (region != ALL && schoolRegion(s) != region) continue
            if (area != ALL && areaKey(s.area) != area) continue
            if (stage != ALL && !s.stages.contains(stage)) continue
            set.add(typeKey(s.type))
        }
        if (selected != ALL) set.add(selected)
        return listOf(ALL) + sortedArabic(set)
    }

    fun areaOptions(rows: List<School>, region: String = ALL): List<String> {
        val set = linkedSetOf<String>()
        for (s in rows) {
            if (s.area.isBlank()) continue
            if (region != ALL && schoolRegion(s) != region) continue
            set.add(areaKey(s.area))
        }
        return listOf(ALL) + sortedArabic(set)
    }

    fun stageOptions(rows: List<School>): List<String> {
        val present = rows.flatMap { it.stages }.toSet()
        val ordered = STAGE_ORDER.filter { present.contains(it) }
        val extra = sortedArabic(present.filterNot { STAGE_ORDER.contains(it) })
        return listOf(ALL) + ordered + extra
    }

    // ---- directory merge (catalogBrowse.js:47-83) ------------------------

    /**
     * Merges the catalogs in order (static, remote, synced, managed) by id, then by
     * name+location identity, then by a legacy area alias. A later row wins on a field, except that
     * a newer official field's evidence is not thrown away by a stale aggregator row.
     */
    fun mergeDirectory(catalogs: List<List<Map<String, Any?>>>): List<Map<String, Any?>> {
        val schools = LinkedHashMap<String, Map<String, Any?>>()
        val ids = HashMap<String, String>()
        val aliases = HashMap<String, String>()

        for (catalog in catalogs) {
            for (school in catalog) {
                val name = school["name"] as? String
                if (name == null || name.isBlank()) continue
                val location = catalogSearchKey(firstNonBlank(school["area"], school["address"], school["gov"]))
                val identity = identityKey(catalogSearchKey(name), location)
                val legacyAreaKey = aliasesOf(school["areaAliases"])
                    .map { identityKey(catalogSearchKey(name), catalogSearchKey(it)) }
                    .firstOrNull { aliases.containsKey(it) }
                val key = (school["id"] as? String)?.let { ids[it] }
                    ?: aliases[identity]
                    ?: (legacyAreaKey?.let { aliases[it] })
                    ?: identity

                val fields = school.filterValues { it != null && it != "" }
                val previous = schools[key]
                val merged = LinkedHashMap<String, Any?>()
                previous?.forEach { (k, v) -> merged[k] = v }
                merged.putAll(fields)

                // A stale aggregator cache must not inherit a newer official field's evidence.
                val edit = fields["schoolEdit"] as? Map<*, *>
                val unconfirmedFields = if (edit?.get("verification") == "unconfirmed") {
                    aliasesOf(edit["fields"])
                } else {
                    emptyList()
                }
                for ((field, evidence) in fieldEvidence(previous)) {
                    if (unconfirmedFields.contains(field)) {
                        val sources = LinkedHashMap(merged["fieldSources"] as? Map<String, Any?> ?: emptyMap())
                        sources.remove(field)
                        merged["fieldSources"] = sources
                        continue
                    }
                    val incoming = fieldEvidence(fields)[field]
                    val newer = incoming != null && ((incoming["checkedAt"] as? String) ?: "") >= ((evidence["checkedAt"] as? String) ?: "")
                    if (!newer) {
                        if (previous != null && previous.containsKey(field)) merged[field] = previous[field] else merged.remove(field)
                        val sources = LinkedHashMap(merged["fieldSources"] as? Map<String, Any?> ?: emptyMap())
                        sources[field] = evidence
                        merged["fieldSources"] = sources
                    }
                }

                merged["aliases"] = (aliasesOf(previous?.get("aliases")) + aliasesOf(fields["aliases"])).distinct()
                merged["areaAliases"] = (aliasesOf(previous?.get("areaAliases")) + aliasesOf(fields["areaAliases"])).distinct()
                schools[key] = merged

                val nameForAlias = merged["name"] as? String
                for (alias in listOfNotNull(nameForAlias) + aliasesOf(merged["aliases"])) {
                    for (area in listOf(location) + aliasesOf(merged["areaAliases"]).map { catalogSearchKey(it) }) {
                        aliases[identityKey(catalogSearchKey(alias), area)] = key
                    }
                }
                (school["id"] as? String)?.let { ids[it] = key }
            }
        }
        return schools.values.toList()
    }

    private fun identityKey(nameKey: String, locationKey: String): String = "$nameKey\u0000$locationKey"

    private fun firstNonBlank(vararg values: Any?): String {
        for (value in values) {
            val text = value as? String
            if (!text.isNullOrBlank()) return text
        }
        return ""
    }

    private fun aliasesOf(value: Any?): List<String> =
        (value as? List<*>)?.filterIsInstance<String>()?.filter { it.isNotBlank() } ?: emptyList()

    /** catalogBrowse.js:38-45 — only a real https source with a valid date counts as evidence. */
    fun fieldEvidence(record: Map<String, Any?>?): Map<String, Map<String, Any?>> {
        val sources = record?.get("fieldSources") as? Map<*, *> ?: return emptyMap()
        val out = LinkedHashMap<String, Map<String, Any?>>()
        for (field in listOf("name", "phone", "address", "url", "area")) {
            val value = sources[field] as? Map<*, *> ?: continue
            val url = value["url"] as? String ?: continue
            val checkedAt = value["checkedAt"] as? String ?: continue
            if (!Regex("^https://\\S+$").matches(url)) continue
            if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(checkedAt)) continue
            @Suppress("UNCHECKED_CAST")
            out[field] = value as Map<String, Any?>
        }
        return out
    }

    // ---- cache (schoolSourceRead.js) -------------------------------------

    data class Payload(val items: List<School>, val syncedAt: String)

    /** A payload is only usable when every item is an object; otherwise the caller gets an empty one. */
    fun payloadValid(items: List<Map<String, Any?>>?): Boolean =
        items != null && items.all { it.isNotEmpty() }

    fun payload(items: List<School>, syncedAt: String?): Payload =
        Payload(items, if (syncedAt != null) syncedAt else "")

    /** Stable identities stop a school from appearing twice when it moves between pages. */
    fun mergeManagedPage(previous: List<School>, next: List<School>): List<School> {
        val rows = LinkedHashMap<String, School>()
        previous.forEach { rows[it.id] = it }
        next.forEach { rows[it.id] = it }
        return rows.values.toList()
    }
}
