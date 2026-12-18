package eg.rafeeq.app.transit

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suggest-a-line backend contract (legacy main, verbatim): Firestore
 * `transitRoutes` read/create under the firestore.rules hasOnly whitelist,
 * `/api/transit` vote/report with server error strings shown as-is.
 */
class TransitWiringLogicTest {

    @Test
    fun submitPayloadStaysInsideRulesWhitelist() {
        val draft = TransitCommunity.draft(
            "microbus", "", "", "", "المنيب", "الجيزة", "", "", "", "", ""
        ) + mapOf("createdByName" to "أحمد", "pointsAwarded" to true)
        val payload = TransitWiringLogic.submitPayload(draft, "uid-1")
        // createdByName/pointsAwarded are outside the rules whitelist: sending
        // either would make every submit fail, so both are dropped here.
        assertTrue(payload.keys.all { it in TransitWiringLogic.CREATE_KEYS })
        assertFalse(payload.containsKey("createdByName"))
        assertFalse(payload.containsKey("pointsAwarded"))
        assertEquals("uid-1", payload["createdBy"])
        assertEquals("unconfirmed", payload["status"])
    }

    @Test
    fun integralDraftNumbersWriteAsIntegers() {
        val draft = TransitCommunity.draft(
            "bus", "", "", "111", "أ", "ب", "ج، د", "5", "", "", ""
        )
        val payload = TransitWiringLogic.submitPayload(draft, "uid-1")
        assertEquals(1L, payload["version"])
        assertEquals(0L, payload["confirmCount"])
        assertEquals(0L, payload["reportCount"])
        assertEquals(listOf("ج", "د"), payload["stops"])
    }

    @Test
    fun anonymousSessionsCannotWrite() {
        assertFalse(TransitWiringLogic.canWrite(null, null))
        assertFalse(TransitWiringLogic.canWrite("uid-1", null))
        assertFalse(TransitWiringLogic.canWrite("uid-1", ""))
        assertFalse(TransitWiringLogic.canWrite("", "a@b.c"))
        assertTrue(TransitWiringLogic.canWrite("uid-1", "a@b.c"))
    }

    @Test
    fun apiAnswersMapToLegacyMessages() {
        assertNull(TransitWiringLogic.apiError(JSONObject().put("ok", true), "fallback"))
        assertEquals(
            "سجّلت تأكيدك على هذا الإصدار من قبل",
            TransitWiringLogic.apiError(
                JSONObject().put("error", "سجّلت تأكيدك على هذا الإصدار من قبل")
                    .put("code", "already_voted"),
                "fallback"
            )
        )
        assertEquals("fallback", TransitWiringLogic.apiError(null, "fallback"))
        assertEquals("fallback", TransitWiringLogic.apiError(JSONObject(), "fallback"))
    }

    @Test
    fun voteAndReportBodiesMatchLegacyContract() {
        val vote = TransitWiringLogic.voteBody("r1")
        assertEquals("vote", vote.getString("action"))
        assertEquals("r1", vote.getString("routeId"))
        val report = TransitWiringLogic.reportBody("r1", "fare_change", " note ", " 7 ")
        assertEquals("report", report.getString("action"))
        assertEquals("fare_change", report.getString("reason"))
        assertEquals("note", report.getString("note"))
        assertEquals("7", report.getString("proposed"))
    }

    @Test
    fun routeMapCarriesIdAndNumericFields() {
        val route = TransitWiringLogic.routeMap(
            "r1",
            mapOf("name" to "خط", "confirmCount" to 3L, "version" to 1L)
        )
        assertEquals("r1", route["id"])
        assertEquals(3.0, route["confirmCount"])
        assertEquals(1.0, route["version"])
    }
}
