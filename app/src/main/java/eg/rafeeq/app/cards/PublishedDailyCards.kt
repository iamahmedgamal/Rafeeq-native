package eg.rafeeq.app.cards

import android.content.Context
import eg.rafeeq.app.datapacks.DataPacks
import org.json.JSONObject
import java.net.URI
import java.time.LocalDate

/**
 * Dashboard-published daily cards on the device (17 Dec).
 *
 * Shape confirmed from the local web code, not guessed:
 * web/src/utils/cardsStudio.js `cardsStudio()` — the published document is
 * `{schemaVersion:1, templates:[{id,title,body,source,palette,published,
 * kind?,attribution?,updatedAt?}], daily?:{pin,from,through,hour,interval,
 * notices}}`, capped at CARD_TEMPLATE_LIMIT = 200 templates, deck ids refused,
 * and the public value carries only published rows
 * (server/_publishedSettings.js). Selection mirrors web dailyCardOn():
 * a live pin wins, otherwise the bundled rotation; the library is the deck
 * plus published cards.
 *
 * Assumption documented: `cardTemplates` is not yet in the server pack
 * classes (server/_packs.js PACK_DOCUMENTS has prayerCard but not
 * cardTemplates), so the live pack API may not carry it until the dashboard
 * lane adds it there. This reader is defensive either way: it accepts the
 * pack envelope `{document:{...}}` or the bare document, validates the whole
 * document before trusting any row (cap 200 included), and every failure
 * falls back to the bundled deck — a bad or absent pack never blanks the day.
 */
object PublishedDailyCards {

    const val PACK_ID = "cardTemplates"
    const val LIMIT = 200

    /**
     * The cap is the document's own, not this file's (22 Dec). The dashboard publishes a card a day and the count
     * only grows, so a cap frozen in the client eventually rejects a document the server considers valid — and the
     * gate is all-or-nothing, so the day's cards vanish for everyone on that build. `maxTemplates` in the published
     * document lets the server raise the ceiling without shipping an APK; [LIMIT] stays the default for a document
     * that does not carry one, and [LIMIT_MAX] bounds what a document may ask for.
     */
    const val LIMIT_MAX = 1000

    private val PALETTES = setOf("nile", "sand", "sea", "night")
    private val KINDS = setOf("devotional", "information", "family", "community", "product", "promo")
    private val ID = Regex("^[a-z0-9_-]{1,40}$")
    private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    data class Published(
        val cards: List<DailyCard>,
        val pin: String = "",
        val pinFrom: String = "",
        val pinThrough: String = "",
    )

    /** Parse + validate a pack body. Null = reject whole document, keep bundled/last-good. */
    fun parse(json: JSONObject): Published? {
        val doc = json.optJSONObject("document") ?: json
        if (doc.optInt("schemaVersion", -1) != 1) return null
        val templates = doc.optJSONArray("templates") ?: return null
        val cap = doc.optInt("maxTemplates", LIMIT).coerceIn(1, LIMIT_MAX)
        if (templates.length() > cap) return null
        val deckIds = DailyCardDeck.DECK.map { it.id }.toSet()
        val seen = HashSet<String>()
        val cards = ArrayList<DailyCard>()
        for (i in 0 until templates.length()) {
            val row = templates.optJSONObject(i) ?: return null
            val id = row.optString("id", "").trim()
            val title = row.optString("title", "").trim()
            val body = row.optString("body", "").trim()
            val source = row.optString("source", "").trim()
            val palette = row.optString("palette", "").trim()
            val kind = row.optString("kind", "").trim()
            if (!ID.matches(id) || !seen.add(id) || id in deckIds) return null
            // Reject an over-long row whole instead of silently cutting a dua/ayah
            // or its attribution in the middle (the document gate is all-or-nothing).
            if (title.isEmpty() || title.length > 64 || body.isEmpty() || body.length > 700 ||
                source.length > 500 || palette !in PALETTES) return null
            if (!isHttpsUrl(source)) return null
            if (kind.isNotEmpty() && kind !in KINDS) return null
            if (row.optBoolean("published", false)) {
                val attribution = row.optString("attribution", "").trim()
                if (attribution.length > 100) return null
                cards.add(
                    DailyCard(
                        id = id, title = title, body = body,
                        // Native kinds: dua | devotional | advice. Dashboard kinds map
                        // onto them; devotional stays devotional, the rest read as advice.
                        kind = if (kind == "devotional") "devotional" else "advice",
                        palette = palette,
                        source = if (attribution.isEmpty()) source else "$attribution — $source",
                    )
                )
            }
        }
        var pin = ""; var from = ""; var through = ""
        val daily = doc.optJSONObject("daily")
        if (daily != null) {
            pin = daily.optString("pin", "").trim()
            from = daily.optString("from", "").trim()
            through = daily.optString("through", "").trim()
            // A pin with no window is "no pin" (web rule); a broken window rejects the document.
            if (pin.isNotEmpty() && from.isEmpty() && through.isEmpty()) {
                pin = ""
            } else if (pin.isNotEmpty()) {
                if (!isRealDate(from) || !isRealDate(through) || from > through) return null
                if (cards.none { it.id == pin }) return null
            }
        }
        return Published(cards, pin, if (pin.isEmpty()) "" else from, if (pin.isEmpty()) "" else through)
    }

    private fun isRealDate(value: String): Boolean =
        DATE.matches(value) && runCatching { LocalDate.parse(value) }.isSuccess

    private fun isHttpsUrl(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)

    fun isValidPack(json: JSONObject): Boolean = parse(json) != null

    /** Installed published cards, or null when no pack has arrived / it does not validate. */
    fun load(context: Context): Published? {
        val text = DataPacks.readInstalledText(context, PACK_ID) ?: return null
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return null
        return parse(json)
    }

    /**
     * Today's card: live dashboard pin first, else the bundled rotation with
     * published cards in the personal slot, else the deck alone. Never null
     * for a valid day — the bundled deck is the floor.
     */
    fun cardForDay(context: Context, day: String): DailyCard? {
        val published = load(context)
        if (published != null && published.pin.isNotEmpty() &&
            day >= published.pinFrom && day <= published.pinThrough
        ) {
            published.cards.firstOrNull { it.id == published.pin }?.let { return it }
        }
        return DailyCardDeck.cardForDay(day, published?.cards ?: emptyList())
    }

    /** Browsable library: bundled deck first, then published cards not already in it. */
    fun library(context: Context): List<DailyCard> {
        val published = load(context)?.cards ?: return DailyCardDeck.DECK
        val ids = DailyCardDeck.DECK.map { it.id }.toSet()
        return DailyCardDeck.DECK + published.filter { it.id !in ids }
    }
}
