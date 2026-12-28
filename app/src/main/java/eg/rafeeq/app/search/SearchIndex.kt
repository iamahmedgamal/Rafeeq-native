package eg.rafeeq.app.search

import eg.rafeeq.app.i18n.HomeProfileChrome

/**
 * The home search box, searching only what the app already holds on the phone: the services corpus, the transit
 * stations, the surahs, the schools, the product catalogue. No network, no server query, nothing invented.
 *
 * Two rules the screen depends on: a group with nothing in it is not returned at all, so an empty section never
 * appears; and when the whole search finds nothing, the result carries a short list of the nearest things instead of
 * an empty list, so the screen can offer something rather than a blank.
 */
data class SearchItem(val group: String, val title: String, val subtitle: String, val target: String, val keywords: String = "") {
    // Normalized once per item, not once per query: with buses/microbus/LRT/BRT
    // the index holds ~2,100 rows, and re-normalizing every title on each
    // keystroke was the heavy part of a search, not the matching.
    internal val normTitle: String by lazy { SearchIndex.norm(title) }
    internal val normKeywords: String by lazy { SearchIndex.norm(keywords) }
}

data class SearchGroup(val name: String, val items: List<SearchItem>)

data class SearchResult(val query: String, val groups: List<SearchGroup>, val nearest: List<SearchItem>) {
    val isEmpty: Boolean get() = groups.isEmpty()
}

object SearchIndex {
    /** The order groups appear in, so the same query always reads the same way. */
    val GROUP_ORDER = listOf("الطوارئ", "الخدمات", "المواصلات", "المصحف", "المدارس", "المنتجات")

    private val alef = Regex("[أإآٱ]")
    private val marks = Regex("[\u064B-\u065F\u0670\u0640]")
    private val spaces = Regex("\\s+")
    fun norm(value: String): String = value.lowercase(java.util.Locale.ROOT)
        .replace(alef, "ا").replace("ة", "ه").replace("ى", "ي").replace("ؤ", "و").replace("ئ", "ي").replace("ء", "")
        .replace(marks, "").replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim().replace(spaces, " ").split(" ").joinToString(" ") { w -> if (w.length > 4 && w.startsWith("ال")) w.drop(2) else w }
        .let { text ->
            if (text.none { it in '٠'..'٩' || it in '۰'..'۹' }) text
            else buildString(text.length) {
                for (ch in text) append(if (ch in '٠'..'٩' || ch in '۰'..'۹') ch.digitToInt().digitToChar() else ch)
            }
        }

    /**
     * [perGroup] is the most items one group may show. Matching is "the title contains the query", ranked so a title
     * that starts with the query comes first and the shorter title wins the tie; a query of several words must match
     * them all, in any order, which is what a person typing «مترو حلوان» expects.
     */
    fun search(
        query: String,
        items: List<SearchItem>,
        perGroup: Int = 4,
        aliases: Map<String, List<String>> = emptyMap()
    ): SearchResult {
        val first = searchExact(query, items, perGroup, aliases)
        if (!first.isEmpty || norm(query).isEmpty()) return first
        // Nothing matched literally. Two local fallbacks, in this order, neither one touching the network:
        // 1) the way people phrase a request in Egyptian Arabic («عايز أطلع باسبور») carries filler words that are
        //    in no title, so the filler is dropped and the content words are searched;
        // 2) a word typed with one slip or a lookalike letter («باسبورت» for «باسبور», «ثاني» for «تاني»).
        val content = stripFiller(norm(query))
        if (content.isNotEmpty() && content != norm(query)) {
            val r = searchExact(content, items, perGroup, aliases)
            if (!r.isEmpty) return r.copy(query = query)
        }
        val fuzzy = fuzzyHits(content.ifEmpty { norm(query) }, items)
        if (fuzzy.isEmpty()) return first
        val groups = GROUP_ORDER.mapNotNull { name ->
            val inGroup = fuzzy.filter { it.group == name }.take(perGroup)
            if (inGroup.isEmpty()) null else SearchGroup(name, inGroup)
        }
        return if (groups.isEmpty()) first else SearchResult(query, groups, emptyList())
    }

    /** Egyptian request wording that no title contains. Normalized the same way as the query. */
    private val FILLER: Set<String> = listOf(
        "عايز", "عايزه", "عاوز", "عاوزه", "محتاج", "محتاجه", "ممكن", "لو", "سمحت", "ازاي", "كيف", "فين", "اعمل", "اعرف",
        "اطلع", "اطلعي", "استخرج", "اطلب", "ابحث", "عن", "علي", "في", "من", "الي", "ال", "انا", "يعني", "ايه", "اي", "كام",
        "نفسي", "عايزين", "اروح", "اسافر", "ضاعت", "ضاع",
    ).map { norm(it) }.toSet()

    internal fun stripFiller(q: String): String =
        q.split(" ").filter { it.isNotEmpty() && it !in FILLER }.joinToString(" ")

    /** Lookalike Arabic letters folded together, for the typo fallback only (never for the exact search). */
    internal fun loose(value: String): String = value
        .replace('ث', 'س').replace('ذ', 'ز').replace('ظ', 'ض').replace('ط', 'ت').replace('ص', 'س').replace('ق', 'ك')
        .replace(Regex("(.)\\1+"), "$1")

    internal fun withinOneEdit(a: String, b: String): Boolean {
        if (a == b) return true
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        while (i < a.length && i < b.length && a[i] == b[i]) i++
        return when {
            a.length == b.length -> a.substring(i + 1) == b.substring(i + 1) ||
                (i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2))
            a.length > b.length -> a.substring(i + 1) == b.substring(i)
            else -> b.substring(i + 1) == a.substring(i)
        }
    }

    private fun fuzzyHits(q: String, items: List<SearchItem>): List<SearchItem> {
        val words = q.split(" ").filter { it.length >= 3 }.map { loose(it) }
        if (words.isEmpty()) return emptyList()
        return items.filter { item ->
            val tw = (item.normTitle + " " + item.normKeywords).split(" ").filter { it.isNotEmpty() }.map { loose(it) }
            words.all { w -> tw.any { t -> t.startsWith(w) || (w.length >= 4 && withinOneEdit(w, t.take(w.length + 1)).let { it || withinOneEdit(w, t) }) } }
        }.sortedBy { it.title.length }.distinctBy { Triple(it.title, it.subtitle, it.target) }
    }

    private fun searchExact(
        query: String,
        items: List<SearchItem>,
        perGroup: Int,
        aliases: Map<String, List<String>>
    ): SearchResult {
        val q = norm(query)
        if (q.isEmpty()) return SearchResult(query, emptyList(), emptyList())
        val words = q.split(" ").filter { it.isNotEmpty() }
        // A colloquial word adds the rows it means, after every literal match: «باسبور» reaches «جواز السفر» without
        // pushing it above a title that really does contain the word typed.
        val viaAlias = aliases.entries.filter { q.contains(norm(it.key)) }.flatMap { it.value }.toSet()
        // Latin query, Arabic titles: «shubra» must reach «شبرا» even on rows
        // (buses, schools, services) that carry no Latin keywords.
        val arabicEquivalents: Map<String, List<String>> = words.associateWith { w ->
            if (w.all { it in 'a'..'z' }) StationLatinNames.arabicForLatin(w).map { norm(it) } else emptyList()
        }
        val hits = items.mapNotNull { item ->
            val t = item.normTitle
            val k = item.normKeywords
            val literal = words.all { w -> t.contains(w) || arabicEquivalents[w].orEmpty().any { t.contains(it) } }
            // Brand/English/alias words find the row too (a product searched by its brand),
            // ranked after every title match so they never push a literal hit down.
            val viaKeywords = k.isNotEmpty() && words.all { w ->
                t.contains(w) || k.contains(w) || arabicEquivalents[w].orEmpty().any { t.contains(it) || k.contains(it) }
            }
            if (!literal && !viaKeywords && item.target !in viaAlias) return@mapNotNull null
            val rank = when {
                t == q -> 0
                t.startsWith(q) -> 1
                !literal && item.target in viaAlias && !viaKeywords -> 5
                !literal -> 4
                words.all { w -> t.split(" ").any { it.startsWith(w) } } -> 2
                else -> 3
            }
            item to (rank to item.title.length)
        }.sortedWith(compareBy({ it.second.first }, { it.second.second }))
            .map { it.first }
            .distinctBy { Triple(it.title, it.subtitle, it.target) }

        val groups = GROUP_ORDER.mapNotNull { name ->
            val inGroup = hits.filter { it.group == name }.take(perGroup)
            if (inGroup.isEmpty()) null else SearchGroup(name, inGroup)
        }
        val known = GROUP_ORDER.toSet()
        val rest = hits.filter { it.group !in known }.take(perGroup)
        val allGroups = if (rest.isEmpty()) groups else groups + SearchGroup(HomeProfileChrome.tr("غير كده"), rest)
        return SearchResult(query, allGroups, if (allGroups.isEmpty()) nearest(q, items) else emptyList())
    }

    /**
     * The nearest thing when nothing matched: items whose title shares the query's first two letters, shortest first.
     * A query with nothing in common returns nothing, and the screen then says so plainly rather than dressing up an
     * unrelated row as a suggestion.
     */
    private fun nearest(q: String, items: List<SearchItem>): List<SearchItem> {
        val head = q.take(2)
        if (head.length < 2) return emptyList()
        return items.filter { it.normTitle.startsWith(head) }
            .sortedBy { it.title.length }
            .distinctBy { it.title }
            .take(3)
    }
}
