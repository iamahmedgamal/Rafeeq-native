package eg.rafeeq.app.search

import eg.rafeeq.app.i18n.TransitServicesChrome

/**
 * The words people actually type, mapped to the corpus rows they mean.
 *
 * The app already knows these equivalences: AssistantGuidance matches «باسبور», «فيش» and «توكيل» to the same service
 * ids to answer an offline question. Reusing that vocabulary here is the app's own data, not new content. A term that
 * means more than one row maps to all of them, and the screen shows every match rather than picking one; a term whose
 * row is not in the corpus resolves to nothing, because the search only ever returns items that exist.
 *
 * i18n-exempt: matching-data — MAP keys are the words people type, in both languages, its values are row
 * ids, and reciterKeywords' Regexes strip id slugs. Input vocabulary, not UI copy: never wrap them in tr()
 * or count them as untranslated strings. latinName() reads the English dictionary directly on purpose, so
 * keywords do not change with the UI language. Guard: scripts/pre-push-check.py section 6.
 */
object SearchAliases {
    val MAP: Map<String, List<String>> = mapOf(
        // national ID
        "بطاقتي" to listOf("service:id-card", "service:id-lost", "service:address-change"),
        "رقم قومي" to listOf("service:id-card", "service:id-lost"),
        "سجل مدني" to listOf("service:id-card", "service:post-services"),
        "بطاقه" to listOf("service:id-card", "service:id-lost"),
        // the cards that are not the national ID
        "تموين" to listOf("service:ration-card", "service:ration-card-service"),
        "ضريب" to listOf("service:tax-card", "service:tax-card-extract"),
        // travel documents
        "باسبور" to listOf("service:passport"),
        "جواز" to listOf("service:passport"),
        "فيش" to listOf("service:criminal-record"),
        "تشبيه" to listOf("service:criminal-record"),
        "توكيل" to listOf("service:notary"),
        "شهر عقاري" to listOf("service:notary"),
        "تحركات" to listOf("service:travel-movements-cert"),
        "اقامه" to listOf("service:address-change"),
        // colloquial / typo variants (Instinct 2026-12-13)
        "رخصة" to listOf("service:lost-driving-license"),
        "الرخص" to listOf("service:lost-driving-license"),
        "بطاقة" to listOf("service:id-card", "service:id-lost"),
        "تجديد" to listOf("service:id-card", "service:passport", "service:lost-driving-license"),
        "جديد" to listOf("service:id-card", "service:passport"),
        // English words for the same rows: an English user types the concept,
        // not the Arabic title. Proper names (stations, reciters) carry their
        // own Latin keywords on their rows — see [latinName] and SearchItems.
        "passport" to listOf("service:passport"),
        "national id" to listOf("service:id-card", "service:id-lost"),
        "id card" to listOf("service:id-card", "service:id-lost"),
        "driving license" to listOf("service:lost-driving-license"),
        "driving licence" to listOf("service:lost-driving-license"),
        "criminal record" to listOf("service:criminal-record"),
        "ration card" to listOf("service:ration-card", "service:ration-card-service"),
        "tax card" to listOf("service:tax-card", "service:tax-card-extract"),
        "notary" to listOf("service:notary"),
        "metro" to listOf("transit"),
        "train" to listOf("transit"),
        "bus" to listOf("transit:buses"),
        "microbus" to listOf("transit:stands"),
        "emergency" to listOf("emergency"),
        "reciter" to listOf("worship"),
        "reader" to listOf("worship"),
        "quran" to listOf("worship"),
        "surah" to listOf("worship"),
        "prayer times" to listOf("worship"),
        "qibla" to listOf("worship"),
        "adhkar" to listOf("worship"),
        "school" to listOf("schools"),
        "product" to listOf("products"),
        "boycott" to listOf("products")
    )

    /**
     * Latin search keywords for an Arabic proper name or a compound title
     * containing one, or empty when no documented spelling exists. Sources,
     * in order: the app's own English dictionary ([TransitServicesChrome.en],
     * read directly, not through `tr()`, so keywords are the same whichever
     * language the UI is in), then [StationLatinNames] — the sourced table
     * covering every metro/LRT/monorail/BRT station and the places named in
     * the microbus hub titles. A name with no documented spelling returns
     * empty and stays Arabic-only; inventing a Latin spelling for it would
     * be a guessed name on a real station.
     */
    fun latinName(arabicName: String): String {
        // The chrome dictionary carries the label the interface shows; the documented table
        // carries the sourced Latin spellings. Search has to answer to both, because they do
        // not always agree ("City of Arts and Culture" in the dictionary, "Arts and Culture
        // City" in the researched table). Neither one replaces the other.
        val key = arabicName.trim()
        val fromChrome = TransitServicesChrome.en[key]
            ?.takeIf { value -> value.any { it in 'A'..'Z' || it in 'a'..'z' } }
        val documented = StationLatinNames.keywordsFor(key)
        // A documented spelling that only differs in case («Ain Helwan» vs «ain helwan») is the same name, not a
        // second one: appending it would print «Ain Helwan ain helwan» and lose the interface's own casing.
        return when {
            fromChrome == null -> documented
            documented.isBlank() || documented.equals(fromChrome, ignoreCase = true) -> fromChrome
            else -> "$fromChrome $documented"
        }
    }

    /**
     * Searchable Latin words from a reciter's own identifiers: the id slug
     * («ar.sudais» → "sudais") and the audio base path the app already
     * ships («…/audio/abdulrahman-sudais/r1» → "abdulrahman sudais").
     * Both are the source's own spellings (mp3quran / EveryAyah), so
     * "Sudais", "Alafasy" and "Husary" find their reciter without a
     * hand-written name table that could drift from the registry.
     */
    fun reciterKeywords(id: String, audioBase: String?): String {
        val slug = id.removePrefix("ar.")
            .replace(Regex("-?\\d+kbps"), "")
            .replace(Regex("-(ketaballah-net|studio)$"), "")
        val baseSlug = audioBase
            ?.substringAfter("/audio/", "")
            ?.substringBefore("/")
            ?.takeIf { it.isNotEmpty() }
            .orEmpty()
        return listOf(slug, baseSlug)
            .flatMap { it.split('-', '_') }
            .filter { it.length > 1 && it.any { ch -> ch in 'a'..'z' } }
            .distinct()
            .joinToString(" ")
    }
}
