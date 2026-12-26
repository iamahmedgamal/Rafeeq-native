package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.transit.bus.BusNormalizers
import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusPlace
import eg.rafeeq.app.transit.bus.SuperJetCity
import eg.rafeeq.app.transit.bus.SuperJetOwnEndpoints
import eg.rafeeq.app.transit.bus.SuperJetOwnNormalizers
import eg.rafeeq.app.transit.liveseats.GoBusLiveEndpoints
import eg.rafeeq.app.transit.liveseats.GoBusLiveSeatsSource
import eg.rafeeq.app.transit.liveseats.HighJetLiveSeatsSource
import eg.rafeeq.app.transit.liveseats.LiveSeatsBlockedException
import eg.rafeeq.app.transit.liveseats.LiveSeatsEngine
import eg.rafeeq.app.transit.liveseats.SuperJetLiveSeatsSource
import eg.rafeeq.app.transit.liveseats.WhiteBusHttp
import eg.rafeeq.app.transit.liveseats.WhiteBusLiveSeatsSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Live wiring for transport batch 2 company groups: GoBus, HighJet and
 * وايت باص on the same LiveSeatsBoardCard as batch 1. Each source is its
 * own engine so one company failing never empties the section; explicit
 * blocks (403/429) open the breaker with no auto-retry. White Bus keeps
 * its Laravel session cookies from page GET to Livewire POST and sends
 * X-Livewire + X-CSRF-TOKEN; its 45-minute self-cache sits inside the
 * source. No account, no token, no seat count invented.
 */
object BusLiveWiring {

    fun goBusEngine(fromName: () -> String, toName: () -> String): LiveSeatsEngine {
        // The picker keeps its cities (Muse, 2026-12-15). GoBus sells from stations, so a city value is
        // expanded to the company's stations inside that city by the source itself; the catalogue is read
        // once and kept, exactly like SuperJet's.
        var stations: List<BusPlace>? = null
        return LiveSeatsEngine(
            listOf(
                GoBusLiveSeatsSource(
                    getJson = { url -> TransitLiveWiring.getJson("gobus", url) },
                    fromName = fromName,
                    toName = toName,
                    stations = {
                        stations ?: TransitLiveWiring.getJson(BusOperatorIds.GOBUS, GoBusLiveEndpoints.REGIONS)
                            ?.let { BusNormalizers.normalizeGoBusPlaces(it) }
                            ?.takeIf { it.isNotEmpty() }
                            ?.also { stations = it }
                    },
                )
            )
        )
    }

    /** [fromId] at board time carries the verified HighJet route id. */
    fun highJetEngine(fromName: () -> String, toName: () -> String): LiveSeatsEngine =
        LiveSeatsEngine(
            listOf(
                HighJetLiveSeatsSource(
                    getJson = { url -> TransitLiveWiring.getJson("highjet", url) },
                    fromName = fromName,
                    toName = toName,
                )
            )
        )

    /**
     * SuperJet, the third live operator. Its own API answers per STATION pair, so one city pair is several calls:
     * the catalogue is fetched once and kept, the source expands the pair and paces the calls itself.
     */
    fun superJetEngine(fromName: () -> String, toName: () -> String): LiveSeatsEngine {
        var catalog: List<SuperJetCity>? = null
        return LiveSeatsEngine(
            listOf(
                SuperJetLiveSeatsSource(
                    getJson = { url -> TransitLiveWiring.getJson(BusOperatorIds.SUPERJET, url) },
                    cities = {
                        catalog ?: TransitLiveWiring.getJson(BusOperatorIds.SUPERJET, SuperJetOwnEndpoints.CITIES)
                            ?.let { SuperJetOwnNormalizers.parseCities(it) }
                            ?.takeIf { it.isNotEmpty() }
                            ?.also { catalog = it }
                    },
                    fromCityName = fromName,
                    toCityName = toName,
                )
            )
        )
    }

    fun whiteBusEngine(fromName: () -> String, toName: () -> String): LiveSeatsEngine =
        LiveSeatsEngine(
            listOf(WhiteBusLiveSeatsSource(WhiteBusSessionHttp, fromName, toName))
        )

    /** Session-cookie HTTP for the وايت باص Livewire search. */
    private object WhiteBusSessionHttp : WhiteBusHttp {
        @Volatile private var cookies: String = ""

        override suspend fun getText(url: String): String? = request(url, null, null)

        override suspend fun postLivewire(
            url: String,
            csrf: String,
            bodyJson: String,
        ): String? = request(url, csrf, bodyJson)

        private suspend fun request(
            url: String,
            csrf: String?,
            bodyJson: String?,
        ): String? = withContext(Dispatchers.IO) {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "text/html,application/json")
                if (cookies.isNotBlank()) setRequestProperty("Cookie", cookies)
                if (bodyJson != null) {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("X-Livewire", "true")
                    csrf?.let { setRequestProperty("X-CSRF-TOKEN", it) }
                }
            }
            try {
                if (bodyJson != null) {
                    conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
                }
                when (conn.responseCode) {
                    in 200..299 -> {
                        conn.headerFields["Set-Cookie"]?.let { set ->
                            // Merge, not replace (build review, 25 Dec): the jar was overwritten with whatever this
                            // one response set, so a session cookie handed out earlier disappeared and the next call
                            // arrived unauthenticated. A name that comes back again takes the newer value.
                            val jar = LinkedHashMap<String, String>()
                            cookies.split(';').map { it.trim() }.filter { it.isNotEmpty() }.forEach { pair ->
                                val name = pair.substringBefore('=').trim()
                                if (name.isNotEmpty()) jar[name] = pair
                            }
                            set.map { it.substringBefore(';').trim() }.filter { it.isNotEmpty() }.forEach { pair ->
                                val name = pair.substringBefore('=').trim()
                                if (name.isNotEmpty()) jar[name] = pair
                            }
                            cookies = jar.values.joinToString("; ")
                        }
                        conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    }
                    403, 429 -> throw LiveSeatsBlockedException("whitebus")
                    else -> null
                }
            } catch (e: LiveSeatsBlockedException) {
                throw e
            } catch (e: Exception) {
                null
            } finally {
                conn.disconnect()
            }
        }
    }
}
