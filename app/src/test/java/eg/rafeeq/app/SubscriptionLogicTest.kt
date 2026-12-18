package eg.rafeeq.app

import eg.rafeeq.app.pro.SubscriptionLogic
import org.junit.Assert.assertEquals
import org.junit.Test

/** Expected values are the output of the legacy fmtDate run in node (Africa/Cairo, en-GB). */
class SubscriptionLogicTest {
    @Test fun fmtDateMatchesNode() {
        val c = listOf("2026-12-04T22:30:00.000Z" to "05/12/2026", "2026-12-31T22:00:00.000Z" to "01/01/2027", "2027-01-01T00:00:00.000Z" to "01/01/2027",
            "2026-06-30T21:30:00.000Z" to "01/07/2026", null to "—", "" to "—", "garbage" to "Invalid Date")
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
