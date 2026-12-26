package eg.rafeeq.app

import eg.rafeeq.app.core.FakeHttp
import eg.rafeeq.app.pro.ui.HttpRewardsApi
import eg.rafeeq.app.pro.ui.RewardsResult
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Response shapes come from what components/RewardsCenter.jsx reads off each action. */
class RewardsApiTest {
    private fun api(json: JSONObject?, token: String? = "t0k") =
        HttpRewardsApi(FakeHttp(mapOf("/api/community" to json))) { token }

    @Test fun storeParsesBalanceXpAndRewards() = runBlocking {
        val j = JSONObject("""{"ok":true,"balance":120,"xp":300,"visible":true,"rewards":[
            {"id":"r1","kind":"frame","target":"f1","title":"إطار ذهبي","titleEn":"Gold","days":30,"cost":50,"minXp":0,"revision":"quote"}]}""")
        val r = api(j).store()
        assertTrue(r is RewardsResult.Ok)
        val s = (r as RewardsResult.Ok).value
        assertEquals(120, s.balance); assertEquals(300, s.xp); assertTrue(s.visible)
        assertEquals(1, s.rewards.size)
        assertEquals("frame", s.rewards[0].kind); assertEquals(30, s.rewards[0].days); assertEquals(50, s.rewards[0].cost); assertEquals("quote", s.rewards[0].revision)
    }

    @Test fun boardReadsRows() = runBlocking {
        val j = JSONObject("""{"ok":true,"rows":[{"name":"sara","xp":420},{"name":"ahmed","xp":310}]}""")
        val r = api(j).board("month")
        val rows = (r as RewardsResult.Ok).value.rows
        assertEquals(listOf("sara", "ahmed"), rows.map { it.name })
        assertEquals(420, rows[0].xp)
    }

    @Test fun failureKeepsTheServerError() = runBlocking {
        val r = api(JSONObject("""{"ok":false,"error":"الخدمة غير متاحة على هذا الخادم"}""")).store()
        assertEquals("الخدمة غير متاحة على هذا الخادم", (r as RewardsResult.Err).message)
    }

    @Test fun unreachableSaysSo() = runBlocking {
        val r = api(null).board("all")
        assertEquals(HttpRewardsApi.OFFLINE, (r as RewardsResult.Err).message)
    }

    @Test fun visibilityAndRedeemReportSuccess() = runBlocking {
        val ok = JSONObject("""{"ok":true}""")
        assertTrue(api(ok).setVisible(false) is RewardsResult.Ok)
        assertTrue(api(ok).redeem("r1", "req-1", 50, "a".repeat(64)) is RewardsResult.Ok)
    }
    @Test fun boardIsOneRequestPerPageAndNullCursorEnds() = runBlocking {
        val requests = mutableListOf<JSONObject>()
        val http = object : eg.rafeeq.app.core.Http {
            override suspend fun getJson(path: String, headers: Map<String, String>) = null
            override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject {
                requests += body
                return if (body.has("cursor")) JSONObject("""{"ok":true,"rows":[],"next":null}""")
                    else JSONObject("""{"ok":true,"rows":[],"next":"later"}""")
            }
        }
        val client = HttpRewardsApi(http) { "test" }
        assertEquals("later", (client.board("month") as RewardsResult.Ok).value.next)
        assertEquals(1, requests.size)
        assertEquals(null, (client.board("month", "later") as RewardsResult.Ok).value.next)
        assertEquals("later", requests[1].getString("cursor"))
    }

    @Test fun redeemSendsExactConsentAndConflictCode() = runBlocking {
        var request: JSONObject? = null
        val http = object : eg.rafeeq.app.core.Http {
            override suspend fun getJson(path: String, headers: Map<String, String>) = null
            override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject {
                request = body
                return JSONObject("""{"ok":false,"code":"reward_quote_changed","error":"changed"}""")
            }
        }
        val out = HttpRewardsApi(http) { "test" }.redeem("r1", "req-1", 50, "a".repeat(64))
        assertEquals(50, request!!.getInt("expectedCost"))
        assertEquals("a".repeat(64), request!!.getString("expectedRevision"))
        assertEquals("reward_quote_changed", (out as RewardsResult.Err).code)
    }

}
