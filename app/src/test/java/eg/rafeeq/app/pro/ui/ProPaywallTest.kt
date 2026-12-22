package eg.rafeeq.app.pro.ui

import android.app.Activity
import eg.rafeeq.app.pro.billing.BillingAvailability
import eg.rafeeq.app.pro.billing.BillingGateway
import eg.rafeeq.app.pro.billing.BillingProduct
import eg.rafeeq.app.pro.billing.EntitlementStore
import eg.rafeeq.app.pro.billing.GrantSource
import eg.rafeeq.app.pro.billing.OwnedPurchase
import eg.rafeeq.app.pro.billing.PaywallState
import eg.rafeeq.app.pro.billing.PurchaseOutcome
import eg.rafeeq.app.pro.billing.ServerSubscription
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeGateway(
    var availabilityValue: BillingAvailability = BillingAvailability.READY,
    var products: List<BillingProduct> = emptyList(),
    var owned: List<OwnedPurchase> = emptyList(),
) : BillingGateway {
    override val availability: StateFlow<BillingAvailability>
        get() = MutableStateFlow(availabilityValue)
    var connectCalls = 0
    var queryCalls = 0
    override suspend fun connect() { connectCalls++ }
    override suspend fun queryProducts(): List<BillingProduct> { queryCalls++; return products }
    override suspend fun launchPurchase(activity: Activity, productId: String, obfuscatedAccountId: String?) =
        PurchaseOutcome.UserCancelled
    override suspend fun queryOwnedPurchases() = owned
    override suspend fun acknowledge(purchaseToken: String) = true
}

class ProPaywallTest {

    private val product = BillingProduct("pro_monthly", "رفيق Pro", "EGP 49.99", "P1M")

    private fun controller(
        gateway: FakeGateway,
        server: ServerSubscription? = null,
    ): ProPaywallController {
        val store = EntitlementStore(gateway, { server }, now = { 1_000L })
        return ProPaywallController(gateway, store)
    }

    @Test fun placeholderIdsMeanHonestUnavailableNoPrice() = runBlocking {
        val c = controller(FakeGateway(BillingAvailability.NOT_CONFIGURED))
        c.load()
        val state = c.paywallState()
        assertTrue(state is PaywallState.Unavailable)
        assertTrue(c.products.value.isEmpty())
    }

    @Test fun noConnectionMeansUnavailable() = runBlocking {
        val c = controller(FakeGateway(BillingAvailability.UNAVAILABLE))
        c.load()
        assertTrue(c.paywallState() is PaywallState.Unavailable)
    }

    @Test fun productsFromPlayRenderWithPlayPrice() = runBlocking {
        val gw = FakeGateway(products = listOf(product))
        val c = controller(gw)
        c.load()
        val state = c.paywallState()
        assertTrue(state is PaywallState.Products)
        assertEquals("EGP 49.99", (state as PaywallState.Products).products[0].formattedPrice)
        assertEquals(1, gw.queryCalls) // prices queried at open, not hardcoded
    }

    @Test fun alreadyProFromServerGrantShowsSource() = runBlocking {
        val c = controller(
            FakeGateway(products = listOf(product)),
            server = ServerSubscription(active = true, manualGrant = true),
        )
        c.load()
        assertEquals(PaywallState.AlreadyPro, c.paywallState())
        assertTrue(c.entitlement.value.sources.contains(GrantSource.MANUAL_GRANT))
        assertTrue(ProPaywallCopy.sourceLabelAr(GrantSource.MANUAL_GRANT).contains("Pro"))
    }

    @Test fun buySuccessRefreshesEntitlement() = runBlocking {
        val gw = FakeGateway(products = listOf(product))
        val c = controller(gw)
        c.load()
        assertFalse(c.entitlement.value.isPro)
        c.buy("pro_monthly") {
            gw.owned = listOf(OwnedPurchase(listOf("pro_monthly"), "tok", true, true))
            PurchaseOutcome.Success(gw.owned[0])
        }
        // knownProductIds are the placeholders until Console IDs land,
        // so the merge cannot credit this ID yet; message stays honest.
        assertTrue(c.messageAr.value!!.contains("استرجاع المشتريات"))
    }

    @Test fun buyCancelIsSilentAndFailureIsHonest() = runBlocking {
        val c = controller(FakeGateway(products = listOf(product)))
        c.load()
        c.buy("pro_monthly") { PurchaseOutcome.UserCancelled }
        assertNull(c.messageAr.value)
        c.buy("pro_monthly") { PurchaseOutcome.Failed(7, "already owned") }
        assertTrue(c.messageAr.value!!.contains("ما كملش"))
    }

    @Test fun restoreReportsFoundOrNotFound() = runBlocking {
        val free = controller(FakeGateway(products = listOf(product)))
        free.load(); free.restore()
        assertTrue(free.messageAr.value!!.contains("ما لقيناش"))

        val pro = controller(
            FakeGateway(products = listOf(product)),
            server = ServerSubscription(active = true),
        )
        pro.load(); pro.restore()
        assertTrue(pro.messageAr.value!!.contains("Pro شغال"))
    }

    @Test fun periodLabelsNeverGuessed() {
        assertEquals("شهري", ProPaywallCopy.periodLabelAr("P1M"))
        assertEquals("كل 3 شهور (مصر فقط)", ProPaywallCopy.periodLabelAr("P3M"))
        assertEquals("سنوي", ProPaywallCopy.periodLabelAr("P1Y"))
        assertNull(ProPaywallCopy.periodLabelAr("P2M"))
        assertNull(ProPaywallCopy.periodLabelAr(null))
    }
}
