package eg.rafeeq.app.pro

import eg.rafeeq.app.pro.billing.BillingAvailability
import eg.rafeeq.app.pro.billing.BillingProduct
import eg.rafeeq.app.pro.billing.EntitlementResolver
import eg.rafeeq.app.pro.billing.EntitlementState
import eg.rafeeq.app.pro.billing.OwnedPurchase
import eg.rafeeq.app.pro.billing.PlayBillingConfig
import eg.rafeeq.app.pro.billing.PaywallModel
import eg.rafeeq.app.pro.billing.PaywallState
import eg.rafeeq.app.pro.billing.ServerSubscription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A second subscription is the failure this guard exists for. Ownership that Play could not read is not "owns
 * nothing", a pending purchase still holds the slot, and a manual or stale server record is not evidence that there is
 * no Play subscription.
 */
class PlayOwnershipGuardTest {
    private val product = BillingProduct("rafeeq_pro_monthly", "رفيق Pro", "EGP 39.99", "P1M")

    private fun owned(pending: Boolean = false) =
        OwnedPurchase(listOf("rafeeq_pro_monthly"), "token", acknowledged = true, autoRenewing = true, pending = pending)

    @Test fun everyConfiguredProductKeepsItsVerifiedConsoleBasePlan() {
        // Verified from the Console: both products active, auto-renewing, one active base plan apiece. Blanking this map
        // takes the existing plans off the shelf, so it is pinned rather than left to a later edit.
        assertEquals(
            mapOf("rafeeq_pro_monthly" to "monthly", "rafeeq_pro_yearly" to "yearly"),
            PlayBillingConfig.PRO_BASE_PLANS,
        )
        assertTrue(PlayBillingConfig.offersConfirmed)
    }

    @Test fun ownershipThatCouldNotBeReadIsNotFree() {
        val state = EntitlementResolver.resolve(emptyList(), null, 0L, ownershipKnown = false)
        assertFalse(state.isPro)
        assertFalse("the screen has to know the read failed", state.ownershipKnown)
    }

    @Test fun aPendingPurchaseGrantsNothingButStillCountsAsOwnership() {
        val state = EntitlementResolver.resolve(listOf(owned(pending = true)), null, 0L)
        assertFalse("Play has not settled it, so it is not a grant", state.isPro)
    }

    @Test fun aManualGrantIsNotProofThatThereIsNoPlaySubscription() {
        val manual = ServerSubscription(active = true, expiresAtMillis = null, manualGrant = true)
        val state = EntitlementResolver.resolve(emptyList(), manual, 0L, ownershipKnown = false)
        assertTrue("the grant still stands", state.isPro)
        assertFalse("but Play was never asked", state.ownershipKnown)
    }

    @Test fun noPriceAndNoBuyButtonWhenOwnershipIsUnknown() {
        val unknown = EntitlementState(isPro = false, loading = false, ownershipKnown = false)
        val state = PaywallModel.state(unknown, BillingAvailability.READY, listOf(product))
        assertTrue("a product list here would be a buy button on a guess", state is PaywallState.OwnershipUnavailable)
    }

    @Test fun aProAccountSeesItsSubscriptionNotAPriceList() {
        val pro = EntitlementState(isPro = true, loading = false, ownershipKnown = true)
        val state = PaywallModel.state(pro, BillingAvailability.READY, listOf(product))
        assertTrue(state is PaywallState.AlreadyPro)
    }

    @Test fun aKnownEmptyOwnershipIsTheOnlyCaseThatOffersProducts() {
        val free = EntitlementState(isPro = false, loading = false, ownershipKnown = true)
        val state = PaywallModel.state(free, BillingAvailability.READY, listOf(product))
        assertTrue(state is PaywallState.Products)
    }
}
