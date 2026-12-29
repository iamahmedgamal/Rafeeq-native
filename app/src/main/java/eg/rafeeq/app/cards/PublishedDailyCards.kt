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
    /**
     * A published bank of at least this many valid rows replaces the bundled rotation (main, 29 Dec 2026).
     * Declared above [LIMIT] because a `const` may only refer to one already declared - the compiler refuses
     * a forward reference, and this file shipped that refusal once.
     */
    const val FULL_BANK = 365

    /**
     * A safety ceiling, not a product limit (main, 29 Dec 2026). The product rule is [FULL_BANK]: 365
     * valid rows make a published bank the year's source. This number exists only to refuse a document
     * that is broken rather than large, so it is derived from that rule and never shown to anyone. It
     * was 200 - a copy of the dashboard studio's own cap - which would have refused the 369-row bank on
     * the cap alone, after every row had already validated.
     */
    const val LIMIT = FULL_BANK * 3

    /**
     * Why the last [parse] refused a document, or null when it accepted one (main, 29 Dec 2026).
     *
     * A refusal is not silent: the app falls back to the bundled deck and the person sees the old
     * rotation, so without a reason nobody can tell a rejected bank from a bank that never arrived.
     * The dashboard studio reads this and shows it - the refusal has to be visible somewhere a person
     * actually looks, not only in a log nobody opens.
     */
    var lastProblem: String? = null
        private set

    private val PALETTES = setOf("nile", "sand", "sea", "night")
    /**
     * The kinds the published document may carry. `hadith` was missing while the bank being prepared
     * for publication carries 157 rows of it, and one unrecognised kind rejected the whole document
     * (main, 29 Dec 2026): every published card would have vanished and the app would have fallen back
     * to the bundled deck, silently. A hadith is its own kind, never an ayah and never advice.
     */
    private val KINDS = setOf("devotional", "information", "family", "community", "product", "promo", "hadith")
    private val ID = Regex("^[a-z0-9_-]{1,40}$")
    private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    data class Published(
        val cards: List<DailyCard>,
        val pin: String = "",
        val pinFrom: String = "",
        val pinThrough: String = "",
    ) {
        /**
         * A bank big enough to be the year's source rather than a handful of extras (main, 29 Dec 2026):
         * 365 valid rows means a different card every day for a year, which is what «كل يوم بطاقة جديدة»
         * asked for. Below it the published rows stay extras on top of the bundled deck.
         */
        val isFullBank: Boolean get() = cards.size >= FULL_BANK
    }

    /** Parse + validate a pack body. Null = reject whole document, keep bundled/last-good. */
    fun parse(json: JSONObject): Published? {
        lastProblem = null
        val doc = json.optJSONObject("document") ?: json
        if (doc.optInt("schemaVersion", -1) != 1) {
            lastProblem = "schemaVersion must be 1, got ${doc.optInt("schemaVersion", -1)}"
            return null
        }
        val templates = doc.optJSONArray("templates")
        if (templates == null) {
            lastProblem = "document has no templates"
            return null
        }
        if (templates.length() > LIMIT) {
            lastProblem = "document has ${templates.length()} rows, the safety ceiling is $LIMIT"
            return null
        }
        // A published row may carry an id the bundled deck also has (main, 29 Dec 2026). The bank and
        // the deck are the same card in two places, not a conflict: when a full bank wins, the bundled
        // deck is never drawn. Refusing those ids would have quietly dropped 19 rows from the 369-row
        // bank - 350 left, under the 365 rule, so the bank could never become the source at all.
        val seen = HashSet<String>()
        val cards = ArrayList<DailyCard>()
        for (i in 0 until templates.length()) {
            val row = templates.optJSONObject(i) ?: continue
            val id = row.optString("id", "").trim()
            val title = row.optString("title", "").trim()
            val body = row.optString("body", "").trim()
            val source = row.optString("source", "").trim()
            val palette = row.optString("palette", "").trim()
            val kind = row.optString("kind", "").trim()
            // One bad row is not a bad bank (main, 29 Dec 2026). This gate used to return null for the
            // whole document, so a single unrecognised kind or palette threw away every good row with
            // it - and a 369-row bank would have arrived as nothing at all. A row that cannot be drawn
            // correctly is skipped; the rest of the document is kept. Structural damage (no schema, no
            // templates, over the cap, a pin that names a card the document does not carry) still
            // rejects the document, because that is not a bad row, it is a bad bank.
            if (!ID.matches(id) || !seen.add(id)) continue
            if (title.isEmpty() || title.length > 64 || body.isEmpty() || body.length > 700) continue
            if (source.length > 500 || !isHttpsUrl(source)) continue
            if (palette !in PALETTES) continue
            if (kind.isNotEmpty() && kind !in KINDS) continue
            if (row.optBoolean("published", false)) {
                val attribution = row.optString("attribution", "").trim()
                if (attribution.length > 100) continue
                cards.add(
                    DailyCard(
                        id = id, title = title, body = body,
                        // Native kinds: dua | devotional | advice | hadith. A dashboard kind keeps its
                        // own meaning where the app has one, and only the kinds the app cannot name fall
                        // back to advice (main, 29 Dec 2026): a hadith mapped to advice would have been
                        // labelled «نصيحة من رفيق» on the card, which is the one thing it must never say.
                        kind = when (kind) {
                            "devotional" -> "devotional"
                            "hadith" -> "hadith"
                            "dua" -> "dua"
                            else -> "advice"
                        },
                        palette = palette,
                        source = if (attribution.isEmpty()) source else "$attribution — $source",
                        // نفس سطر المصدر بس لوحده، للرسم على صورة الكارت (DailyCardArt).
                        attribution = attribution.ifEmpty { null },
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
                if (!isRealDate(from) || !isRealDate(through) || from > through) {
                    lastProblem = "pin window is not a real date range: $from .. $through"
                    return null
                }
                if (cards.none { it.id == pin }) {
                    lastProblem = "pin «$pin» names a card this document does not carry"
                    return null
                }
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
        // A bank of 365+ valid rows is the year's source, not a handful of extras (main, 29 Dec 2026):
        // the bundled deck stops being the rotation and becomes the floor for the days the document
        // cannot answer. The rotation rules themselves are untouched - the pool is what changed.
        if (published != null && published.isFullBank) {
            return DailyCardDeck.cardForDay(day, personal = emptyList(), deck = published.cards)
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
