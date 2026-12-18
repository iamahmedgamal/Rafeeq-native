package eg.rafeeq.app.transit.ui

import android.content.Context
import eg.rafeeq.app.transit.MiniJson
import eg.rafeeq.app.transit.bus.SuperJetOwnEndpoints
import eg.rafeeq.app.transit.bus.SuperJetOwnNormalizers
import eg.rafeeq.app.transit.bus.SuperJetSeatCache
import eg.rafeeq.app.transit.liveseats.EnrLiveSeatsSource
import eg.rafeeq.app.transit.liveseats.LiveSeatsBlockedException
import eg.rafeeq.app.transit.liveseats.LiveSeatsEngine
import eg.rafeeq.app.transit.trainfares.TrainFareTable
import eg.rafeeq.app.transit.trainfares.TrainFaresPack
import eg.rafeeq.app.transit.trainfares.TrainFaresParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Live wiring for transport batch 1 (metro / trains / SuperJet).
 *
 * The three screens already exist (MetroTab, TrainsScreenHost,
 * IntercityTab + BusBoardHost); what was missing is the HTTP injection
 * the live-seats batches documented as "wiring at push": ENR seats,
 * SuperJet own-API seats, and the verified train-fare table. This file
 * is that seam, and nothing else — no screen is rewritten here.
 *
 * Rules carried through: every source fails alone (engine/cache
 * contract), an explicit block (403/429) opens the breaker with no
 * auto-retry, empty answers are never cached as "no route", and no
 * seat count or fare is ever invented. Naming: «وايت باص» never
 * «أبيض باص»; «سكك حديد مصر» / «قطارات مصر» never «السكة الحديدية».
 */
object TransitLiveWiring {

    /** Logcat tag for the live-seats HTTP seam; the screenshot round reads it back. */
    private const val LIVE_TAG = "RafeeqLive"

    /**
     * GET [url] -> parsed JSON (MiniJson values), null on any failure.
     * 403/429 throw [LiveSeatsBlockedException] so the engine breaker
     * stops blind retries. Read-only, no account, no token, no cookies.
     */
    suspend fun getJson(operator: String, url: String): Any? = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
        }
        var code = -1
        try {
            code = conn.responseCode
            // Every live-seats call logs its operator, status and body size, so a round can tell
            // «no trips on sale» apart from «the operator refused this caller» (2026-12-15).
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            android.util.Log.i(LIVE_TAG, "GET $operator status=$code bytes=${body?.length ?: 0} url=$url")
            when (code) {
                in 200..299 -> body?.let { MiniJson.parse(it) }
                403, 429 -> throw LiveSeatsBlockedException(operator)
                else -> null
            }
        } catch (e: LiveSeatsBlockedException) {
            android.util.Log.w(LIVE_TAG, "BLOCKED $operator status=$code url=$url")
            throw e
        } catch (e: Exception) {
            android.util.Log.w(LIVE_TAG, "FAILED $operator status=$code ${e.javaClass.simpleName}: ${e.message} url=$url")
            null
        } finally {
            conn.disconnect()
        }
    }

    /** ENR (سكك حديد مصر) live-seats engine; station names feed row labels only. */
    fun enrEngine(fromName: () -> String, toName: () -> String): LiveSeatsEngine =
        LiveSeatsEngine(
            listOf(
                EnrLiveSeatsSource(
                    getJson = { url -> getJson("enr", url) },
                    fromName = fromName,
                    toName = toName,
                )
            )
        )

    /**
     * SuperJet own-API seat cache: station ids in, available_seats out.
     * Names are display labels only; matching/merging stays exact in
     * [SuperJetOwnNormalizers.mergeSeats].
     */
    fun superJetCache(fromName: () -> String, toName: () -> String): SuperJetSeatCache =
        SuperJetSeatCache(fetch = { fromStationId, toStationId, date ->
            val payload = getJson(
                "superjet",
                SuperJetOwnEndpoints.searchUrl(fromStationId, toStationId, date),
            ) ?: return@SuperJetSeatCache null
            SuperJetOwnNormalizers.parseSearchTrips(
                payload, date.toString(), fromName(), toName(),
            )
        })

    /**
     * Verified train-fare table from the bundled pack; an absent pack is
     * an honest empty table (no row = no price), never a crash and
     * never a computed fare. Pack file lands via checkout.
     */
    fun trainFareTable(context: Context): TrainFareTable = try {
        val text = context.assets.open(TrainFaresPack.ASSET)
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        TrainFaresParser.parse(text)
    } catch (e: Exception) {
        TrainFaresParser.parse("")
    }
}
