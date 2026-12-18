package eg.rafeeq.app.transit.busdata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FareRuleTest {

    @Test
    fun `microbus fare fields in pack are dropped, never shown`() {
        val pack = BusDataParser.parse(
            """{"collective_minibus_lines":[{"line":"12","route_ar":"المنيب - الجيزة",
               "fare_egp":9,"fare_now_egp":10,"price":9}]}""",
        )
        val line = pack.lines.single()
        assertNull(line.fare)
        assertNull(line.fareLabelAr(null))
    }

    @Test
    fun `servis fare table is ignored entirely`() {
        val pack = BusDataParser.parse(
            """{"servis_fares_dec2026":[{"category":"سرفيس","fare_now_egp":8,"source_id":"press"}],
               "collective_minibus_lines":[{"line":"3","route_ar":"أ - ب"}]}""",
        )
        assertTrue(pack.lines.all { it.fare == null && it.fareLabelAr("صحافة") == null })
    }

    @Test
    fun `public bus fare shows published price, official flag from pack`() {
        val pack = BusDataParser.parse(
            """{"cta_lines":[{"id":"c1","line":"100","fare_egp":13,"route_ar":"أ - ب"}]}""",
        )
        assertEquals("13 جنيه", pack.lines.single().fareLabelAr(null))
    }

    @Test
    fun `suggestion requires registered user and sane amount`() {
        assertTrue(
            MicrobusFareSuggest.validate("minibus-12", "12", 9.0, null, null, "2026-12-12")
                is MicrobusFareSuggest.Result.Error,
        )
        assertTrue(
            MicrobusFareSuggest.validate("minibus-12", "12", 0.0, "uid1", "أحمد", "2026-12-12")
                is MicrobusFareSuggest.Result.Error,
        )
        assertTrue(
            MicrobusFareSuggest.validate("minibus-12", "12", 900.0, "uid1", "أحمد", "2026-12-12")
                is MicrobusFareSuggest.Result.Error,
        )
        val ok = MicrobusFareSuggest.validate("minibus-12", "12", 9.0, "uid1", "أحمد", "2026-12-12")
        assertTrue(ok is MicrobusFareSuggest.Result.Ok)
        val payload = (ok as MicrobusFareSuggest.Result.Ok).suggestion.submitPayload()
        assertEquals("pending", payload["status"])
    }

    @Test
    fun `only approved suggestion shows, labelled user-suggested never official`() {
        val base = MicrobusFareSuggestion(
            lineId = "minibus-12", lineLabel = "12", amountEgp = 9.0,
            suggestedByUid = "uid1", suggestedByName = "أحمد",
            createdAtIso = "2026-12-12T10:00:00",
        )
        assertNull(base.publicLabelAr()) // pending hidden
        assertNull(base.copy(state = FareReviewState.REJECTED).publicLabelAr())
        val approved = base.copy(
            state = FareReviewState.APPROVED, reviewedAtIso = "2026-12-13T09:00:00",
        ).publicLabelAr()!!
        assertTrue(approved.contains("9 جنيه"))
        assertTrue(approved.contains("مقترحة من مستخدم"))
        assertTrue(approved.contains("مش رسمية"))
        assertTrue(approved.contains("2026-12-13"))
    }
}
