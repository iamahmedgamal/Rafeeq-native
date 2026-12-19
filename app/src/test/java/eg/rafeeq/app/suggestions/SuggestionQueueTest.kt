package eg.rafeeq.app.suggestions

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import parity.resourceText

/**
 * The port against the JavaScript it came from.
 *
 * `suggestions_cases.json` was produced by running the live legacy modules (`src/utils/suggestions.js`,
 * `src/utils/barcodeMiss.js` in `iamahmedgamal/Rafeeq`) in node on 19 Dec 2026 and checking in what they answered.
 * Every case below feeds the same inputs to the Kotlin port, so a drift in the document id, a bound, or a problem
 * line fails here instead of turning into a second row for the same suggestion in the reviewer's queue.
 *
 * One legacy branch has no case: a payload that is not an object. [SuggestionQueue.Draft] holds a
 * `Map<String, String>`, so the shape the legacy rejects cannot be built in Kotlin at all.
 */
class SuggestionQueueTest {

    private val cases: JSONObject by lazy { JSONObject(resourceText("suggestions_cases.json")) }

    private fun target(o: JSONObject?): SuggestionQueue.Target = SuggestionQueue.Target(
        kind = o?.optString("kind").orEmpty(),
        id = o?.optString("id").orEmpty(),
        label = o?.optString("label").orEmpty(),
    )

    private fun payload(o: JSONObject?): Map<String, String>? {
        if (o == null || o.length() == 0) return null
        val out = linkedMapOf<String, String>()
        for (key in o.keys()) out[key] = o.optString(key)
        return out
    }

    @Test fun vocabularyMatchesTheLiveModule() {
        val types = cases.getJSONObject("types")
        assertEquals(cases.getJSONArray("typeKeys").toList(), SuggestionQueue.TYPE_KEYS)
        for (key in types.keys()) assertEquals(types.getString(key), SuggestionQueue.TYPES[key])
        assertEquals(cases.getJSONArray("targetKinds").toList(), SuggestionQueue.TARGET_KINDS)
        val statuses = cases.getJSONObject("statuses")
        for (key in statuses.keys()) assertEquals(statuses.getString(key), SuggestionQueue.STATUSES[key])
        val reasons = cases.getJSONObject("rejectReasons")
        for (key in reasons.keys()) assertEquals(reasons.getString(key), SuggestionQueue.REJECT_REASONS[key])
        assertEquals(cases.getInt("defaultPoints"), SuggestionQueue.DEFAULT_POINTS)
        assertEquals(cases.getInt("maxPoints"), SuggestionQueue.MAX_POINTS)
        val limits = cases.getJSONObject("limits")
        assertEquals(limits.getInt("textMin"), SuggestionQueue.Limits.TEXT_MIN)
        assertEquals(limits.getInt("textMax"), SuggestionQueue.Limits.TEXT_MAX)
        assertEquals(limits.getInt("nameMax"), SuggestionQueue.Limits.NAME_MAX)
        assertEquals(limits.getInt("targetIdMax"), SuggestionQueue.Limits.TARGET_ID_MAX)
        assertEquals(limits.getInt("targetLabelMax"), SuggestionQueue.Limits.TARGET_LABEL_MAX)
        assertEquals(limits.getInt("payloadValueMax"), SuggestionQueue.Limits.PAYLOAD_VALUE_MAX)
    }

    @Test fun shortHashIsTheLegacyFnv1a() {
        val rows = cases.getJSONArray("shortHash")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            assertEquals(row.getString("expect"), SuggestionQueue.shortHash(row.getString("text")))
        }
    }

    @Test fun dayIsTheUtcDay() {
        assertEquals(cases.getLong("day"), SuggestionQueue.day(cases.getLong("now")))
    }

    @Test fun subjectGroupsTheSameWayTheLegacyDoes() {
        val rows = cases.getJSONArray("subject")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            assertEquals(
                row.getString("expect"),
                SuggestionQueue.subject(target(row.optJSONObject("target")), payload(row.optJSONObject("payload"))),
            )
        }
    }

    @Test fun documentIdIsTheLegacyId() {
        val rows = cases.getJSONArray("docId")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            assertEquals(
                row.getString("expect"),
                SuggestionQueue.docId(
                    uid = row.getString("uid"),
                    type = row.getString("type"),
                    target = target(row.optJSONObject("target")),
                    payload = payload(row.optJSONObject("payload")),
                    text = row.optString("text"),
                    nowMs = row.getLong("now"),
                ),
            )
        }
    }

    @Test fun problemLinesAreTheLegacyLines() {
        val rows = cases.getJSONArray("problem")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val draft = SuggestionQueue.Draft(
                type = row.optString("type"),
                text = row.optString("text"),
                target = target(row.optJSONObject("target")),
                name = row.optString("name"),
                payload = payload(row.optJSONObject("payload")),
            )
            assertEquals(row.getString("expect"), SuggestionQueue.problem(draft).orEmpty())
        }
    }

    @Test fun aProductDraftCarriesItsOwnTargetAndPayload() {
        val draft = SuggestionQueue.draft(
            type = "product",
            text = " منتج ناقص ",
            target = SuggestionQueue.Target("app", "", ""),
            productName = " جبنة ",
            gtin = " 6223000350065 ",
        )
        assertEquals(SuggestionQueue.Target("product", "6223000350065", "جبنة"), draft.target)
        assertEquals("6223000350065", draft.payload?.get("gtin"))
        assertEquals("جبنة", draft.payload?.get("name"))
        // The same product suggested from the general card and from the product sheet is one row.
        assertEquals(
            SuggestionQueue.docId("uidA1", "product", draft.target, draft.payload, "منتج ناقص", 1797696378000),
            "uidA1_20806_product_product_g6223000350065",
        )
        // Anything that is not a product keeps the target it was given and carries no payload.
        val general = SuggestionQueue.draft("general", "فكرة", SuggestionQueue.Target("app", "", ""))
        assertNull(general.payload)
        assertEquals("app", general.target.kind)
    }

    @Test fun countLabelsReadAsWords() {
        val rows = cases.getJSONArray("countLabel")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            assertEquals(row.getString("expect"), SuggestionQueue.barcodeReportCountLabel(row.getInt("count")))
        }
    }

    @Test fun aBarcodeIsEightToFourteenDigitsAndNothingElse() {
        val rows = cases.getJSONArray("validMiss")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            assertEquals(row.getBoolean("expect"), BarcodeMissQueue.validCode(row.getString("code")))
        }
    }

    @Test fun theReportNameIsOneLineAndNeverABareNumber() {
        val rows = cases.getJSONArray("reportName")
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val value = if (row.isNull("value")) null else row.getString("value")
            assertEquals(row.getString("expect"), BarcodeMissQueue.reportName(value))
        }
    }

    @Test fun reportStatesMapLikeTheLegacy() {
        val states = cases.getJSONArray("missState")
        for (i in 0 until states.length()) {
            val row = states.getJSONObject(i)
            assertEquals(row.getString("expect"), BarcodeMissQueue.missReportState(outcome(row.getString("result"))))
        }
        val silent = cases.getJSONArray("silentState")
        for (i in 0 until silent.length()) {
            val row = silent.getJSONObject(i)
            assertEquals(row.getString("expect"), BarcodeMissQueue.silentAutoReportState(outcome(row.getString("result"))))
        }
    }

    @Test fun aDeviceRemembersTheLastTwoHundredCodesWithoutRepeats() {
        var codes = emptyList<String>()
        for (i in 0 until 250) codes = BarcodeMissQueue.withRemembered(codes, "%08d".format(i))
        assertEquals(BarcodeMissQueue.MAX_REMEMBERED, codes.size)
        assertEquals("00000050", codes.first())
        assertEquals("00000249", codes.last())
        val again = BarcodeMissQueue.withRemembered(codes, "00000249")
        assertEquals(BarcodeMissQueue.MAX_REMEMBERED, again.size)
        assertFalse(again.dropLast(1).contains("00000249"))
        assertTrue(again.last() == "00000249")
    }

    private fun outcome(result: String): BarcodeMissQueue.Outcome = when (result) {
        "sent" -> BarcodeMissQueue.Outcome.Sent
        "skipped" -> BarcodeMissQueue.Outcome.Already
        "signin" -> BarcodeMissQueue.Outcome.SignIn
        else -> BarcodeMissQueue.Outcome.Failed
    }

    private fun org.json.JSONArray.toList(): List<String> =
        (0 until length()).map { optString(it) }
}
