package eg.rafeeq.app

import eg.rafeeq.app.pro.SubscriptionLogic
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The expected values were the legacy fmtDate output run in node (Africa/Cairo, en-GB, dd/MM/yyyy).
 *
 * SPEC CHANGED ON PURPOSE (19 Dec, main's written decision): the app now prints dates in the Arabic month
 * shape it already owns («5 ديسمبر 2026», Latin numerals) and the website keeps its numeric format, because
 * app and site are different surfaces. So these expectations are rewritten to the new shape, not relaxed:
 * a wrong day, month or year still fails, and "—" / "Invalid Date" still have to come back unchanged.
 */
class SubscriptionLogicTest {
    @Test fun fmtDateMatchesNode() {
        val c = listOf("2026-12-04T22:30:00.000Z" to "5 ديسمبر 2026", "2026-12-31T22:00:00.000Z" to "1 يناير 2027", "2027-01-01T00:00:00.000Z" to "1 يناير 2027",
            "2026-06-30T21:30:00.000Z" to "1 يوليو 2026", null to "—", "" to "—", "garbage" to "Invalid Date")
        for ((i, o) in c) assertEquals("input $i", o, SubscriptionLogic.fmtDate(i))
    }
    @Test fun planLabelsIncludeTheEgyptOnlyQuarterlyStorePlan() {
        assertEquals("شهري", SubscriptionLogic.planLabel("rafeeq_pro_monthly"))
        assertEquals("3 شهور (مصر فقط)", SubscriptionLogic.planLabel("rafeeq_pro_quarterly"))
        assertEquals("سنوي", SubscriptionLogic.planLabel("rafeeq_pro_yearly"))
    }

    @Test fun redeemGate() {
        assertEquals(false, SubscriptionLogic.canRedeem("abc", false)); assertEquals(true, SubscriptionLogic.canRedeem("abcd", false)); assertEquals(false, SubscriptionLogic.canRedeem("abcd", true))
    }
}
