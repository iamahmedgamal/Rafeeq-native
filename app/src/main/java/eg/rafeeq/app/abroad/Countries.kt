package eg.rafeeq.app.abroad

import android.content.Context
import org.json.JSONObject

/**
 * The documented country table behind «سفر وفلوس» (19 Dec): 20 countries, each with its currency and the code the
 * ISO 4217 list publishes, read from CLDR and SIX and carrying the date it was read.
 *
 * The name shown is the one a person says — «السعودية», «بريطانيا», «أمريكا» — not the formal one on the passport
 * page: this is a label in a card, not a document (main, 19 Dec: Ahmed dislikes making the world bigger than it is).
 * The formal name stays in the data and is what a search matches.
 *
 * Three currencies have no published symbol (Turkey, Malaysia, Russia — CLDR publishes none). They show the currency
 * name instead; a symbol invented here would be worse than a word that is true.
 */
object Countries {
    data class Row(
        val iso2: String,
        val nameAr: String,
        val nameEn: String,
        val currencyCode: String,
        val currencyAr: String,
        val currencyEn: String,
        val symbol: String,
        val readDate: String,
    ) {
        /** The symbol when the standards publish one, else the currency's own name. Never an invented glyph. */
        val money: String get() = symbol.takeIf { it.isNotBlank() } ?: currencyAr
    }

    /** What a person calls the country, with the formal name kept in the data for search. */
    private val everyday = mapOf(
        "SA" to "السعودية",
        "AE" to "الإمارات",
        "GB" to "بريطانيا",
        "US" to "أمريكا",
        "OM" to "عمان",
    )

    @Volatile private var cached: List<Row>? = null

    fun all(context: Context): List<Row> {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: runCatching {
                val text = context.assets.open("data/countries.json").bufferedReader().use { it.readText() }
                val rows = JSONObject(text).optJSONArray("countries") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until rows.length()) {
                        val o = rows.optJSONObject(i) ?: continue
                        val iso = o.optString("iso2").trim()
                        if (iso.isEmpty()) continue
                        val formal = o.optString("name_ar").trim()
                        add(
                            Row(
                                iso2 = iso,
                                nameAr = everyday[iso] ?: formal,
                                nameEn = o.optString("name_en").trim(),
                                currencyCode = o.optString("currency_code").trim(),
                                currencyAr = o.optString("currency_name_ar").trim(),
                                currencyEn = o.optString("currency_name_en").trim(),
                                symbol = o.optString("currency_symbol").trim(),
                                readDate = o.optString("read_date").trim(),
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList()).also { cached = it }
        }
    }
}
