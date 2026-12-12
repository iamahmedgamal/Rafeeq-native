package eg.rafeeq.app.pro

import eg.rafeeq.app.pro.billing.BillingAvailability
import eg.rafeeq.app.pro.billing.BillingProduct
import eg.rafeeq.app.pro.billing.EntitlementResolver
import eg.rafeeq.app.pro.billing.GrantSource
import eg.rafeeq.app.pro.billing.PaywallModel
import eg.rafeeq.app.pro.billing.PaywallState
import eg.rafeeq.app.pro.billing.PlayBillingConfig
import eg.rafeeq.app.pro.billing.ServerSubscription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What is left of the ownership guard once the server owns the entitlement.
 *
 * The guard against a second subscription now lives where the purchase is launched: the gateway refuses to open a
 * flow while Play's ownership cannot be read, and counts a pending purchase as ownership. Two tests that used to live
 * here asserted that `EntitlementResolver` refused to grant Pro while Play was unreadable; the resolver no longer
 * takes Play ownership at all, so there is nothing left for them to assert and they are gone rather than kept green
 * against a branch nothing reaches.
 */
class PlayOwnershipGuardTest {
    private val product = BillingProduct(
        productId = "rafeeq_pro_monthly", basePlanId = "monthly", offerToken = "offer-monthly",
        title = "رفيق Pro", formattedPrice = "EGP 39.99", billingPeriodIso = "P1M",
    )

    @Test fun everyConfiguredProductKeepsItsVerifiedConsoleBasePlan() {
        // Verified from the Console: all three are active with one auto-renewing base plan apiece. Blanking or renaming
        // an entry takes a plan off the shelf, so the map is pinned rather than left to a later edit.
        assertEquals(
            mapOf(
                "rafeeq_pro_monthly" to "monthly",
                "rafeeq_pro_yearly" to "yearly",
                "rafeeq_pro_quarterly" to "quarterly",
            ),
            PlayBillingConfig.PRO_BASE_PLANS,
        )
        assertTrue(PlayBillingConfig.offersConfirmed)
        assertEquals(PlayBillingConfig.PRO_BASE_PLANS.keys.toList(), PlayBillingConfig.PRO_PRODUCT_IDS)
    }

    @Test fun aServerGrantWithoutPlayBehindItIsLabelledServer() {
        val household = ServerSubscription(active = true, expiresAtMillis = 1_900_000_000_000L)
        val state = EntitlementResolver.resolve(household, 1_800_000_000_000L)
        assertTrue("the household term still counts", state.isPro)
        assertEquals(setOf(GrantSource.SERVER_SUBSCRIPTION), state.sources)
        assertTrue(PaywallModel.state(state, BillingAvailability.READY, listOf(product)) is PaywallState.AlreadyPro)
    }

    @Test fun aVerifiedPlayPurchaseIsLabelledPlay() {
        val play = ServerSubscription(active = true, expiresAtMillis = 1_900_000_000_000L, playBacked = true)
        val state = EntitlementResolver.resolve(play, 1_800_000_000_000L)
        assertEquals(setOf(GrantSource.PLAY_PURCHASE), state.sources)
    }

    @Test fun anExpiredServerRecordGrantsNothing() {
        val stale = ServerSubscription(active = true, expiresAtMillis = 1_000L, playBacked = true)
        val state = EntitlementResolver.resolve(stale, 2_000L)
        assertFalse("an expired term is not Pro", state.isPro)
        assertTrue(state.sources.isEmpty())
    }
}
