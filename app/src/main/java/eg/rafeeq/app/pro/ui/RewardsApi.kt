package eg.rafeeq.app.pro.ui

import eg.rafeeq.app.i18n.ProTravelChrome

import eg.rafeeq.app.core.Http
import org.json.JSONArray
import org.json.JSONObject

/**
 * The backend client behind [RewardsCenter], matching the legacy adminApi calls in components/RewardsCenter.jsx:
 * POST /api/community with an action, the signed-in member's bearer token, and the fields each action takes.
 * The legacy aborts a call after 20s and falls back to these same two sentences; the shared Http seam owns its timeout.
 */
class HttpRewardsApi(private val http: Http, private val token: suspend () -> String?) : RewardsApi {
    /**
     * One call for every action. A thrown failure (no signal, a dropped connection, the read timeout) is turned into
     * the same null the seam returns for a body that is not JSON, so every action below lands on its own offline
     * result instead of taking the screen down. The legacy has the same shape: its fetch is inside try/catch and
     * falls back to [OFFLINE].
     */
    private suspend fun call(body: JSONObject): JSONObject? {
        return try {
            val t = token()
            http.postJson("/api/community", body, if (t.isNullOrEmpty()) emptyMap() else mapOf("Authorization" to "Bearer $t"))
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { null }
    }

    private fun fail(j: JSONObject) = RewardsResult.Err(j.optString("error").ifEmpty { ProTravelChrome.tr("خطأ") })

    override suspend fun store(): RewardsResult<RewardsStore> {
        val j = call(JSONObject().put("action", "points_store")) ?: return RewardsResult.Err(OFFLINE)
        if (!j.optBoolean("ok")) return fail(j)
        val arr = j.optJSONArray("rewards") ?: JSONArray()
        val rewards = (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { o ->
                Reward(o.optString("id"), o.optString("kind"), o.optString("target"), o.optString("title"),
                    o.optString("titleEn"), o.optInt("days"), o.optInt("cost"), o.optInt("minXp"))
            }
        }
        return RewardsResult.Ok(RewardsStore(j.optInt("balance"), j.optInt("xp"), j.optBoolean("visible"), rewards))
    }

    /** The legacy follows `next` until it is empty, so one call can be several pages. */
    override suspend fun board(period: String): RewardsResult<List<BoardRow>> {
        val out = mutableListOf<BoardRow>()
        var cursor: String? = null
        val seenCursors = mutableSetOf<String>()
        var pages = 0
        do {
            val body = JSONObject().put("action", "points_board").put("period", period)
            if (cursor != null) body.put("cursor", cursor)
            val j = call(body) ?: return RewardsResult.Err(OFFLINE)
            if (!j.optBoolean("ok")) return fail(j)
            val rows = j.optJSONArray("rows") ?: JSONArray()
            for (i in 0 until rows.length()) {
                rows.optJSONObject(i)?.let { o -> out.add(BoardRow(o.optString("name"), o.optInt("xp"))) }
            }
            cursor = j.optString("next").ifEmpty { null }
            // A server repeating its cursor looped this forever, growing `out`
            // without bound. A repeat (or an absurd page count) ends the walk.
            if (cursor != null && !seenCursors.add(cursor)) break
        } while (cursor != null && ++pages < 50)
        return RewardsResult.Ok(out)
    }

    override suspend fun setVisible(visible: Boolean): RewardsResult<Unit> =
        write(JSONObject().put("action", "points_visibility").put("visible", visible))

    override suspend fun redeem(rewardId: String, requestId: String): RewardsResult<Unit> =
        write(JSONObject().put("action", "points_redeem").put("rewardId", rewardId).put("requestId", requestId))

    private suspend fun write(body: JSONObject): RewardsResult<Unit> {
        val j = call(body) ?: return RewardsResult.Err(OFFLINE)
        return if (j.optBoolean("ok")) RewardsResult.Ok(Unit) else fail(j)
    }

    companion object { val OFFLINE: String get() = ProTravelChrome.tr("تعذر الاتصال بالخادم") }
}
