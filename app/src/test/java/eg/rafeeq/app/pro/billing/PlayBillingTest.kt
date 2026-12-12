package eg.rafeeq.app.pro.billing

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeBillingGateway(
    var owned: List<OwnedPurchase> = emptyList(),
    var products: List<BillingProduct> = emptyList(),
) : BillingGateway {
    override val availability: StateFlow<BillingAvailability> =
        MutableStateFlow(BillingAvailability.READY)
    val acknowledged = mutableListOf<String>()
    override suspend fun connect() {}
    override suspend fun queryProducts() = products
    override suspend fun launchPurchase(activity: Activity, productId: String) =
        PurchaseOutcome.UserCancelled
    override suspend fun queryOwnedPurchases() = owned
    override suspend fun acknowledge(purchaseToken: String): Boolean {
        acknowledged += purchaseToken
        return true
    }
}

class PlayBillingTest {

    private val ids = listOf("pro_monthly", "pro_yearly")
    private fun owned(id: String, ack: Boolean = true) =
        OwnedPurchase(listOf(id), "token-$id", ack, autoRenewing = true)

    @Test fun emptyInputsMeanFree() {
        val s = EntitlementResolver.resolve(emptyList(), null, 1_000, ids)
        assertFalse(s.isPro)
        assertTrue(s.sources.isEmpty())
    }

    @Test fun playPurchaseGrantsPro() {
        val s = EntitlementResolver.resolve(listOf(owned("pro_yearly")), null, 1_000, ids)
        assertTrue(s.isPro)
        assertEquals(setOf(GrantSource.PLAY_PURCHASE), s.sources)
    }

    @Test fun unknownProductDoesNotGrant() {
        val s = EntitlementResolver.resolve(listOf(owned("other_app")), null, 1_000, ids)
        assertFalse(s.isPro)
    }

    @Test fun manualGrantCountsAndIsLabelled() {
        val server = ServerSubscription(active = true, manualGrant = true)
        val s = EntitlementResolver.resolve(emptyList(), server, 1_000, ids)
        assertTrue(s.isPro)
        assertEquals(setOf(GrantSource.MANUAL_GRANT), s.sources)
    }

    @Test fun expiredServerSubscriptionDoesNotGrant() {
        val server = ServerSubscription(active = true, expiresAtMillis = 500)
        val s = EntitlementResolver.resolve(emptyList(), server, 1_000, ids)
        assertFalse(s.isPro)
    }

    @Test fun paywallHonestWhenUnconfigured() {
        val state = PaywallModel.state(
            EntitlementState.Free, BillingAvailability.NOT_CONFIGURED, emptyList()
        )
        assertTrue(state is PaywallState.Unavailable)
    }

    @Test fun paywallShowsProductsFromPlayOnly() {
        val products = listOf(BillingProduct("pro_monthly", "Pro", "EGP 49.99", "P1M"))
        val state = PaywallModel.state(
            EntitlementState.Free, BillingAvailability.READY, products
        )
        assertEquals(PaywallState.Products(products), state)
    }

    @Test fun storeAcknowledgesUnacknowledgedPurchase() = runBlocking {
        val fake = FakeBillingGateway(owned = listOf(owned("pro_monthly", ack = false)))
        val store = EntitlementStore(fake, serverSubscription = { null }, now = { 1_000 })
        store.refresh()
        assertEquals(listOf("token-pro_monthly"), fake.acknowledged)
    }

    @Test fun theConsoleIdsAreTheOnesTheAppAsks() {
        // The ids the Play Console publishes for Rafeeq Pro. A placeholder here would leave the paywall saying
        // «غير متاح» however the Console is set up, so the config has to read configured and the ids have to be
        // the published ones.
        // The quarterly plan joined the published ids on 12 Dec (saved as an inactive draft in the Console): the app
        // asks for it too, and monthly and yearly are still there.
        assertEquals(listOf("rafeeq_pro_monthly", "rafeeq_pro_yearly", "rafeeq_pro_quarterly"), PlayBillingConfig.PRO_PRODUCT_IDS)
        assertTrue(PlayBillingConfig.isConfigured)
    }
}
