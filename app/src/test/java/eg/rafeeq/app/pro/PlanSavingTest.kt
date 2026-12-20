package eg.rafeeq.app.pro

import org.junit.Assert.assertEquals
import org.junit.Test

/** «أوفر ٪» per currency — the numbers main stated on 21 Dec. */
class PlanSavingTest {

    private val plans = ManualPro.DEFAULT_PLANS

    private fun plan(id: String) = plans.first { it.id == id }

    @Test
    fun instapaySavingsAreOnPounds() {
        assertEquals(14, ManualPro.savingPercent(plans, plan("quarterly"), paypal = false))
        assertEquals(28, ManualPro.savingPercent(plans, plan("yearly"), paypal = false))
    }

    @Test
    fun paypalSavingsAreOnDollars() {
        // $5 against 3 × $2 = $6 (16.67%), and $10 against 12 × $2 = $24 (58.33%) — the large yearly saving is
        // correct on dollars; the bug was comparing dollars against a pound monthly plan.
        assertEquals(16, ManualPro.savingPercent(plans, plan("quarterly"), paypal = true))
        assertEquals(58, ManualPro.savingPercent(plans, plan("yearly"), paypal = true))
    }

    @Test
    fun aMonthlyPlanHasNoSaving() {
        assertEquals(0, ManualPro.savingPercent(plans, plan("monthly"), paypal = false))
    }
}
