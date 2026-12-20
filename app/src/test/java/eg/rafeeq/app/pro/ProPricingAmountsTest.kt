package eg.rafeeq.app.pro

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The amounts come from settings/pricing, the document a receipt is checked against. settings/pro used to carry its
 * own copy of the numbers, and that copy is how the dashboard showed one price while the app still asked for 129.
 */
class ProPricingAmountsTest {

    private val base = ManualPro.defaults()

    @Test fun thePriceOfRecordWins() {
        val pricing = JSONObject().put("monthlyEgp", 34.99).put("quarterlyEgp", 89.99).put("yearlyEgp", 299.99)
        val cfg = ManualPro.withPricingAmounts(base, pricing)
        assertEquals("three months is the owner's price", 89.99, cfg.plans.first { it.id == "quarterly" }.amount, 0.001)
        assertEquals("monthly is untouched", 34.99, cfg.plans.first { it.id == "monthly" }.amount, 0.001)
    }

    @Test fun aMissingDocumentLeavesThePlansAlone() {
        val cfg = ManualPro.withPricingAmounts(base, null)
        assertEquals("nothing to read means nothing changes", base.plans, cfg.plans)
    }

    @Test fun anImpossibleAmountCannotZeroAPrice() {
        val pricing = JSONObject().put("quarterlyEgp", 0).put("monthlyEgp", -5).put("yearlyEgp", "299.99")
        val cfg = ManualPro.withPricingAmounts(base, pricing)
        assertEquals("a zero is not a price", 89.99, cfg.plans.first { it.id == "quarterly" }.amount, 0.001)
        assertEquals("a negative is not a price", 34.99, cfg.plans.first { it.id == "monthly" }.amount, 0.001)
        assertEquals("a string is not a number", 299.99, cfg.plans.first { it.id == "yearly" }.amount, 0.001)
    }

    @Test fun theLinksAndTheNoteSurvive() {
        val pricing = JSONObject().put("quarterlyEgp", 89.99)
        val cfg = ManualPro.withPricingAmounts(base, pricing)
        assertEquals("the note is settings/pro's business", base.note, cfg.note)
        assertEquals("the routes are settings/pro's business", base.routes, cfg.routes)
    }

    @Test fun paymentRoutesAreNeverMissing() {
        // An empty/absent settings/pro used to leave the screen saying
        // «الدفع مش متاح» with no way to pay (sweep 10-pro-plans). The
        // owner's published links are the fallback; a dashboard route
        // replaces its fallback by id.
        assertTrue("defaults are payable", ManualPro.defaults().payable)
        assertEquals(listOf("instapay", "paypal"), ManualPro.configFrom(null).routes.map { it.id })
        val pro = JSONObject(
            """{"routes":[{"id":"instapay","label":"إنستاباي","url":"https://ipn.eg/S/example/instapay/abc"}]}""",
        )
        val cfg = ManualPro.configFrom(pro)
        assertEquals("dashboard link wins", "https://ipn.eg/S/example/instapay/abc", cfg.route("instapay")?.url)
        assertEquals("unpublished route keeps its fallback", ManualPro.DEFAULT_ROUTES.first { it.id == "paypal" }.url, cfg.route("paypal")?.url)
    }

    @Test fun settingsProCannotCarryItsOwnPrice() {
        val pro = org.json.JSONObject(
            """{"plans":[{"id":"quarterly","label":"تلات شهور","amount":129,"months":3}]}""",
        )
        val cfg = ManualPro.configFrom(pro)
        assertEquals("the stale copy in settings/pro is ignored", 89.99, cfg.plans.first { it.id == "quarterly" }.amount, 0.001)
    }

    @Test fun sixPricesSurviveDashboardAndCache() {
        val pricing = JSONObject("""{"monthlyEgp":40,"quarterlyEgp":90,"yearlyEgp":300,"monthlyUsd":3.5,"quarterlyUsd":9,"yearlyUsd":28}""")
        val cfg = ManualPro.withPricingAmounts(base, JSONObject(pricing.toString()))
        assertEquals(listOf(40.0, 90.0, 300.0), cfg.plans.map { it.amount })
        assertEquals(listOf(3.5, 9.0, 28.0), cfg.plans.map { it.amountUsd })
        assertEquals("$3.50", cfg.plans.first().priceTextFor("paypal"))
        assertEquals(33, ManualPro.savingPercent(cfg.plans, cfg.plans.last(), true))
    }

    @Test fun independentCurrencyFallback() {
        val cfg = ManualPro.withPricingAmounts(base, JSONObject("""{"monthlyUsd":4,"yearlyUsd":-1,"quarterlyUsd":0.009}"""))
        assertEquals(base.plans.map { it.amount }, cfg.plans.map { it.amount })
        assertEquals(listOf(4.0, 5.0, 10.0), cfg.plans.map { it.amountUsd })
    }
}
