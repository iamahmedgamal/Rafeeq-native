package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.normaliseBusPlaceName
import java.time.Instant
import java.time.LocalDate

/**
 * White Bus live seats — NO JSON API; Laravel Livewire page.
 *
 * VERIFIED (Instinct live; page structure re-verified with one GET
 * 2026-12-11, https://whitebusegypt.com/ar, 200, ~84KB):
 * - Page carries <meta name="csrf-token" content="..."> and one
 *   wire:snapshot="{&quot;data&quot;:{&quot;fromStation&quot;:null,
 *   &quot;toStation&quot;:null,&quot;date&quot;:null,
 *   &quot;tripType&quot;:&quot;one_way&quot;,...},
 *   &quot;memo&quot;:{&quot;name&quot;:&quot;trip-search&quot;,...},
 *   &quot;checksum&quot;:&quot;...&quot;}" component.
 * - Station <option value="35">الأقصر</option> lists (ids + Arabic
 *   names) are in the page; form is wire:submit="search" with
 *   wire:model fromStation / toStation / date.
 * - Search = POST /livewire/update, header X-Livewire: true,
 *   X-CSRF-TOKEN from the meta, body
 *   {"components":[{"snapshot":"<verbatim snapshot string>",
 *     "updates":{"fromStation":..,"toStation":..,"date":"yyyy-MM-dd"},
 *     "calls":[{"path":"","method":"search","params":[]}]}]}
 *   (standard Livewire 3 update shape; the exact response HTML
 *   trip-block markup is NOT verified — extraction below is
 *   defensive and count-only, see risks in the batch manifest).
 *
 * Two requests per search, so this source self-caches 45 minutes
 * per route/date (inside the 30-60m rule) on top of the engine's
 * 15-minute live window. Failure at any step = null (engine serves
 * last value with age, or nothing + booking link). A page whose
 * snapshot/csrf cannot be found is a shape change -> blocked signal
 * so the breaker stops us hammering a changed site.
 */
object WhiteBusLiveEndpoints {
    const val BASE = "https://whitebusegypt.com"
    const val SEARCH_PAGE = "$BASE/ar"
    // No fixed update path: Livewire publishes a per-install one inside the page
    // (livewireScriptConfig -> "uri"), and posting to /livewire/update answers 405.
    const val BOOKING_SITE = BASE
    const val SELF_CACHE_MS = 45 * 60 * 1000L
}

data class WhiteBusStation(val id: String, val nameAr: String)

object WhiteBusLiveNormalizers {

    fun csrfToken(html: String): String? =
        Regex("""name="csrf-token"\s+content="([^"]+)"""").find(html)?.groupValues?.get(1)
            ?: Regex("""content="([^"]+)"\s+name="csrf-token"""").find(html)?.groupValues?.get(1)

    /**
     * The Livewire update URI the page publishes for this install. A POST to the guessed
     * /livewire/update path answers 405 and the error body then parses as a page with no trips,
     * which is how this source returned empty without anyone noticing.
     */
    fun updateUri(html: String): String? {
        val m = Regex(""""uri":"([^"]+)"""").find(html) ?: return null
        // What the page says is data from someone else's server, so it is resolved and checked before it is used
        // as a destination (build review, 25 Dec): a relative path is joined onto this site, and anything that is
        // not https on the same host is refused rather than posted to. Before this, an absolute URL in the page
        // would have sent the Livewire payload - and its CSRF token - wherever that URL pointed.
        val raw = m.groupValues[1].replace("\\/", "/").trim()
        if (raw.isEmpty()) return null
        val absolute = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else WhiteBusLiveEndpoints.BASE + "/" + raw.trimStart('/')
        val parsed = runCatching { java.net.URI(absolute) }.getOrNull() ?: return null
        val host = parsed.host?.lowercase() ?: return null
        if (parsed.scheme?.lowercase() != "https") return null
        if (host != java.net.URI(WhiteBusLiveEndpoints.BASE).host?.lowercase()) return null
        return absolute
    }

    /**
     * The rendered HTML out of the Livewire JSON envelope. There is no array of trips in the
     * response: the only data is components[0].effects.html, and in the raw body every Arabic
     * character is a \uXXXX escape, so a regex over the raw text can never match a word.
     */
    fun htmlFromEnvelope(responseText: String): String {
        val m = Regex(""""html":"((?:[^"\\]|\\.)*)""""").find(responseText)
        return unescapeJsonString(m?.groupValues?.get(1) ?: responseText)
    }

    private fun unescapeJsonString(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    '"' -> { sb.append('"'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    '/' -> { sb.append('/'); i += 2 }
                    'u' -> {
                        val hex = s.substring(i + 2, minOf(i + 6, s.length))
                        val code = hex.toIntOrNull(16)
                        if (code == null) { sb.append(n); i += 2 } else { sb.append(code.toChar()); i += 6 }
                    }
                    else -> { sb.append(n); i += 2 }
                }
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    /** Verbatim snapshot JSON string (HTML entities unescaped), or null. */
    fun snapshot(html: String): String? {
        val raw = Regex("""wire:snapshot="([^"]+)"""").find(html)?.groupValues?.get(1) ?: return null
        val json = raw.replace("&quot;", "\"").replace("&amp;", "&")
        return if (json.contains("\"trip-search\"")) json else null
    }

    /** Station options from the page selects, de-duplicated by id. */
    fun parseStations(html: String): List<WhiteBusStation> {
        val seen = LinkedHashMap<String, WhiteBusStation>()
        for (m in Regex("""<option\s+value="(\d+)"[^>]*>([^<]+)""").findAll(html)) {
            val id = m.groupValues[1]
            val name = m.groupValues[2].trim()
            if (name.isNotEmpty() && id !in seen) seen[id] = WhiteBusStation(id, name)
        }
        return seen.values.toList()
    }

    /** Exact-normalised station lookup; ambiguous -> null, never a guess. */
    fun stationForPickerName(stations: List<WhiteBusStation>, pickerName: String): WhiteBusStation? {
        val key = normaliseBusPlaceName(pickerName)
        if (key.isEmpty()) return null
        return stations.filter { normaliseBusPlaceName(it.nameAr) == key }.singleOrNull()
    }

    private fun jsonEscape(s: String): String = buildString {
        for (c in s) when (c) {
            '"' -> append("\\\""); '\\' -> append("\\\\")
            '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
            else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
        }
    }

    /** Livewire 3 update body for the trip-search component. */
    fun updateBody(snapshot: String, fromId: String, toId: String, date: LocalDate): String =
        """{"components":[{"snapshot":"${jsonEscape(snapshot)}","updates":{"fromStation":${fromId.toIntOrNull() ?: "\"${jsonEscape(fromId)}\""},"toStation":${toId.toIntOrNull() ?: "\"${jsonEscape(toId)}\""},"date":"$date"},"calls":[{"path":"","method":"search","params":[]}]}]}"""

    // The card says «40 مقعد متاح», verified on the real response 2026-12-12; «مقعد متبق» never appears
    // on this site, which is why the old patterns matched nothing.
    private val SEATS_PATTERNS = listOf(
        Regex("""(\d+)\s*(?:مقعد|كرسي)\s*متاح"""),
        Regex("""(\d+)\s*(?:seats?\s+(?:available|left)|مقعد(?:اً|ا)?\s+متبق|كرسي\s+متبق)""", RegexOption.IGNORE_CASE),
        Regex("""(?:متبقي|المتبقي)\s*[:：]?\s*(\d+)\s*(?:مقعد|كرسي)"""),
    )
    private val TIME_PATTERN = Regex("""\b([01]\d|2[0-3]):([0-5]\d)\b""")

    /**
     * Seats-left extraction from the Livewire response HTML.
     * Count-only honesty: every explicit "X seats left / X مقعد متبق"
     * becomes one trip with that count; departure time is attached
     * only when a HH:mm appears in the same text chunk before the
     * count. No pattern = empty list (answered, nothing readable),
     * never an invented count or hour.
     */
    fun parseSeatsHtml(html: String, date: LocalDate, fromName: String, toName: String): List<LiveTrip> {
        val text = html
            .replace(Regex("""<script[\s\S]*?</script>"""), " ")
            .replace(Regex("""<[^>]+>"""), " ")
            .replace("&nbsp;", " ")
        val trips = ArrayList<LiveTrip>()
        for (pattern in SEATS_PATTERNS) {
            for (m in pattern.findAll(text)) {
                val seats = lsSeats(m.groupValues[1]) ?: continue
                val before = text.substring(maxOf(0, m.range.first - 240), m.range.first)
                val time = TIME_PATTERN.findAll(before).lastOrNull()?.value
                trips += LiveTrip(
                    id = "whitebus:${date}:${time ?: "?"}:${trips.size}",
                    operator = BusOperatorIds.WHITEBUS,
                    departAt = time?.let { "${date}T$it:00" },
                    fromName = fromName,
                    toName = toName,
                    seatsLeft = seats,
                    bookingUrl = WhiteBusLiveEndpoints.BOOKING_SITE,
                )
                if (trips.size >= 80) return trips
            }
            if (trips.isNotEmpty()) break // first pattern that matched owns the page shape
        }
        return trips.sortedBy { it.departAt ?: "9999" }
    }
}

/** HTTP injection: page GET as text; Livewire POST returns response text (HTML/JSON envelope). */
interface WhiteBusHttp {
    suspend fun getText(url: String): String?
    /** Throws LiveSeatsBlockedException on 403/429. */
    suspend fun postLivewire(url: String, csrf: String, bodyJson: String): String?
}

class WhiteBusLiveSeatsSource(
    private val http: WhiteBusHttp,
    private val fromName: () -> String = { "" },
    private val toName: () -> String = { "" },
    private val now: () -> Instant = { Instant.now() },
) : LiveSeatsSource {
    override val operator = BusOperatorIds.WHITEBUS
    override val bookingUrl = WhiteBusLiveEndpoints.BOOKING_SITE

    private data class Entry(val trips: List<LiveTrip>, val at: Instant)
    private val selfCache = HashMap<String, Entry>()
    override fun dataReadAt(fromId: String, toId: String, date: LocalDate): Instant? =
        selfCache["$fromId>$toId@$date"]?.at

    override suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip>? {
        if (fromId.isEmpty() || toId.isEmpty()) return null
        val key = "$fromId>$toId@$date"
        selfCache[key]?.let {
            if (now().toEpochMilli() - it.at.toEpochMilli() <= WhiteBusLiveEndpoints.SELF_CACHE_MS) {
                return it.trips
            }
        }
        val page = http.getText(WhiteBusLiveEndpoints.SEARCH_PAGE) ?: return null
        val csrf = WhiteBusLiveNormalizers.csrfToken(page)
        val snapshot = WhiteBusLiveNormalizers.snapshot(page)
        val updateUri = WhiteBusLiveNormalizers.updateUri(page)
        if (csrf == null || snapshot == null || updateUri == null) {
            // Shape changed under us: stop via breaker, do not retry blind.
            throw LiveSeatsBlockedException(operator)
        }
        val response = http.postLivewire(
            updateUri, csrf,
            WhiteBusLiveNormalizers.updateBody(snapshot, fromId, toId, date),
        ) ?: return null
        val html = WhiteBusLiveNormalizers.htmlFromEnvelope(response)
        val trips = WhiteBusLiveNormalizers.parseSeatsHtml(html, date, fromName(), toName())
        if (trips.isNotEmpty()) selfCache[key] = Entry(trips, now())
        return trips
    }
}
