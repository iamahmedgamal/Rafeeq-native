package eg.rafeeq.app.pro.billing

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeBillingGateway(
    var owned: List<OwnedPurchase> = emptyList(),
    var products: List<BillingProduct> = emptyList(),
) : BillingGateway {
    override val availability: StateFlow<BillingAvailability> =
        MutableStateFlow(BillingAvailability.READY)
    val acknowledged = mutableListOf<String>()
    val launched = mutableListOf<String>()
    override suspend fun connect() {}
    override suspend fun queryProducts() = products
    override suspend fun launchPurchase(activity: Activity, product: BillingProduct): PurchaseOutcome {
        launched += product.basePlanId
        return PurchaseOutcome.UserCancelled
    }
    override suspend fun queryOwnedPurchases() = owned
    override suspend fun acknowledge(purchaseToken: String): Boolean {
        acknowledged += purchaseToken
        return true
    }
}

class PlayBillingTest {

    private fun owned(id: String, ack: Boolean = true) =
        OwnedPurchase(listOf(id), "token-$id", ack, autoRenewing = true)

    private fun offer(basePlan: String, token: String, tags: List<String> = emptyList()) =
        OfferOption(basePlanId = basePlan, offerToken = token, offerTags = tags,
            formattedPrice = "EGP 99.99", billingPeriodIso = "P3M")

    // --- the entitlement comes from the server record, never from Play ownership on the device ---

    @Test fun emptyInputsMeanFree() {
        val s = EntitlementResolver.resolve(null, 1_000)
        assertFalse(s.isPro)
        assertTrue(s.sources.isEmpty())
    }

    @Test fun playOwnershipAloneDoesNotGrant() {
        // The device owning a subscription is not an entitlement: the server has to have verified the
        // token and written subscriptions/{uid}. EntitlementResolver no longer takes the owned list.
        val s = EntitlementResolver.resolve(ServerSubscription(active = false), 1_000)
        assertFalse(s.isPro)
        assertFalse(GrantSource.PLAY_PURCHASE in s.sources)
    }

    @Test fun verifiedPlayPurchaseIsLabelledPlay() {
        val server = ServerSubscription(active = true, expiresAtMillis = 5_000, playBacked = true)
        val s = EntitlementResolver.resolve(server, 1_000)
        assertTrue(s.isPro)
        assertEquals(setOf(GrantSource.PLAY_PURCHASE), s.sources)
    }

    @Test fun manualGrantCountsAndIsLabelled() {
        val server = ServerSubscription(active = true, manualGrant = true)
        val s = EntitlementResolver.resolve(server, 1_000)
        assertTrue(s.isPro)
        assertEquals(setOf(GrantSource.MANUAL_GRANT), s.sources)
    }

    @Test fun expiredServerSubscriptionDoesNotGrant() {
        val server = ServerSubscription(active = true, expiresAtMillis = 500, playBacked = true)
        val s = EntitlementResolver.resolve(server, 1_000)
        assertFalse(s.isPro)
    }

    // --- the store hands tokens to the server and never acknowledges on the device ---

    @Test fun storeVerifiesInsteadOfAcknowledging() = runBlocking {
        val fake = FakeBillingGateway(owned = listOf(owned("rafeeq_pro_monthly", ack = false)))
        val verified = mutableListOf<String>()
        val store = EntitlementStore(
            gateway = fake,
            verifyPurchase = { p -> verified += p.purchaseToken; VerifyResult.Verified },
            serverSubscription = { ServerSubscription(active = true, playBacked = true) },
            now = { 1_000 },
        )
        store.refresh()
        assertEquals(listOf("token-rafeeq_pro_monthly"), verified)
        assertTrue("the device must not acknowledge", fake.acknowledged.isEmpty())
        assertTrue(store.state.value.isPro)
    }

    @Test fun verifiedButNotYetActiveIsNotPro() = runBlocking {
        val fake = FakeBillingGateway(owned = listOf(owned("rafeeq_pro_monthly", ack = false)))
        val store = EntitlementStore(
            gateway = fake,
            verifyPurchase = { VerifyResult.Pending },
            serverSubscription = { null },
            now = { 1_000 },
        )
        store.refresh()
        assertFalse(store.state.value.isPro)
        assertTrue(fake.acknowledged.isEmpty())
    }

    @Test fun rejectedTokenIsNotProAndSaysWhy() = runBlocking {
        val fake = FakeBillingGateway(owned = listOf(owned("rafeeq_pro_monthly", ack = false)))
        val store = EntitlementStore(
            gateway = fake,
            verifyPurchase = { VerifyResult.Rejected("bound_elsewhere", "الاشتراك ده مربوط بحساب تاني") },
            serverSubscription = { null },
            now = { 1_000 },
        )
        store.refresh()
        assertFalse(store.state.value.isPro)
        assertEquals("الاشتراك ده مربوط بحساب تاني", store.state.value.verifyNoteAr)
    }

    @Test fun unreachableServerKeepsTheLastAnswerAndDoesNotGrant() = runBlocking {
        val fake = FakeBillingGateway(owned = listOf(owned("rafeeq_pro_monthly", ack = false)))
        val store = EntitlementStore(
            gateway = fake,
            verifyPurchase = { VerifyResult.Unreachable("مش قادرين نتأكد") },
            serverSubscription = { null },
            now = { 1_000 },
        )
        store.refresh()
        assertFalse(store.state.value.isPro)
        assertEquals("مش قادرين نتأكد", store.state.value.verifyNoteAr)
    }

    @Test fun anAlreadyLiveAccountIsNotReverifiedOnEveryRefresh() = runBlocking {
        val fake = FakeBillingGateway(owned = listOf(owned("rafeeq_pro_monthly", ack = true)))
        var calls = 0
        val store = EntitlementStore(
            gateway = fake,
            verifyPurchase = { calls++; VerifyResult.Verified },
            serverSubscription = { ServerSubscription(active = true, playBacked = true) },
            now = { 1_000 },
        )
        store.refresh()
        assertEquals(0, calls)
        assertTrue(store.state.value.isPro)
    }

    @Test fun otherProductsAreNotVerified() = runBlocking {
        val fake = FakeBillingGateway(owned = listOf(owned("other_app_sub", ack = false)))
        var calls = 0
        val store = EntitlementStore(
            gateway = fake,
            verifyPurchase = { calls++; VerifyResult.Verified },
            serverSubscription = { null },
            now = { 1_000 },
        )
        store.refresh()
        assertEquals(0, calls)
        assertFalse(store.state.value.isPro)
    }

    @Test fun aPlanPlayDoesNotReturnIsSimplyAbsent() {
        // monthly and yearly are live in 175 countries; the quarterly plan is Egypt only, which is the scope that was
        // authorised. Outside Egypt Play does not return that product at all, so two rows appear and the quarterly row
        // never does — a missing product is a coverage fact, not an error to report or a plan to invent.
        val offers = listOf(
            offer("monthly", "tok-monthly"),
            offer("yearly", "tok-yearly"),
        )
        val picked = PlayBillingConfig.PRO_BASE_PLANS.keys.mapNotNull { id ->
            val wanted = PlayBillingConfig.PRO_BASE_PLANS.getValue(id)
            pickOffer(offers, wanted)?.let { id to it.offerToken }
        }
        assertEquals(listOf("rafeeq_pro_monthly", "rafeeq_pro_yearly"), picked.map { it.first })
        assertEquals(null, picked.firstOrNull { it.first == "rafeeq_pro_quarterly" })
    }

    // --- the base plan is named, and there is no first-offer fallback ---

    @Test fun namedBasePlanWinsOverTheFirstOffer() {
        val offers = listOf(offer("weekly", "tok-weekly"), offer("quarterly", "tok-quarterly"))
        assertEquals("tok-quarterly", pickOffer(offers, "quarterly")?.offerToken)
    }

    @Test fun unknownBasePlanIsNoOfferNotTheFirstOne() {
        val offers = listOf(offer("weekly", "tok-weekly"), offer("monthly", "tok-monthly"))
        assertNull(pickOffer(offers, "quarterly"))
    }

    @Test fun theDefaultUntaggedOfferIsPreferred() {
        val offers = listOf(offer("quarterly", "tok-promo", listOf("promo")), offer("quarterly", "tok-default"))
        assertEquals("tok-default", pickOffer(offers, "quarterly")?.offerToken)
    }

    @Test fun aSingleTargetedOfferIsTakenAsItIs() {
        val offers = listOf(offer("quarterly", "tok-only", listOf("promo")))
        assertEquals("tok-only", pickOffer(offers, "quarterly")?.offerToken)
    }

    // --- paywall state ---

    @Test fun paywallHonestWhenUnconfigured() {
        val state = PaywallModel.state(
            EntitlementState.Free, BillingAvailability.NOT_CONFIGURED, emptyList()
        )
        assertTrue(state is PaywallState.Unavailable)
    }

    @Test fun paywallShowsProductsFromPlayOnly() {
        val products = listOf(
            BillingProduct("pro_monthly", "monthly", "offer-monthly", "Pro", "EGP 49.99", "P1M")
        )
        val state = PaywallModel.state(
            EntitlementState.Free, BillingAvailability.READY, products
        )
        assertEquals(PaywallState.Products(products), state)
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
