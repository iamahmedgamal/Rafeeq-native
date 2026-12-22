package eg.rafeeq.app.pro.billing

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Group 9 of the 22 Dec review: a source that could not answer is not a source that said no.
 *
 * The paying user this file protects is the one on a flaky connection: Play or Firestore fails for a moment, the
 * refresh used to write «free» over a Pro grant the user had already paid for, and the wall then offered them a
 * second purchase of the thing they own. The mirror rule is kept too — a source that DOES answer «no purchase» is
 * authoritative and revokes, so the fix does not turn a lost subscription into a permanent grant.
 */
class EntitlementKeepTest {

    private class Gateway(
        var owned: List<OwnedPurchase> = emptyList(),
        var playFails: Boolean = false,
    ) : BillingGateway {
        override val availability: StateFlow<BillingAvailability> = MutableStateFlow(BillingAvailability.READY)
        override suspend fun connect() = Unit
        override suspend fun queryProducts(): List<BillingProduct> = emptyList()
        override suspend fun launchPurchase(activity: Activity, productId: String, obfuscatedAccountId: String?) =
            PurchaseOutcome.UserCancelled
        override suspend fun queryOwnedPurchases(): List<OwnedPurchase> {
            if (playFails) throw IllegalStateException("play is not answering")
            return owned
        }
        override suspend fun acknowledge(purchaseToken: String): Boolean = true
    }

    private val purchase = OwnedPurchase(
        productIds = listOf(PlayBillingConfig.PRO_PRODUCT_IDS.first()),
        purchaseToken = "token-token-token-token-1234",
        acknowledged = true,
        autoRenewing = true,
    )

    @Test
    fun aPlayQueryThatFailedKeepsThePurchaseItHad() = runBlocking {
        val gateway = Gateway(owned = listOf(purchase))
        val store = EntitlementStore(gateway, serverSubscription = { null }, now = { 1_000L })

        store.refresh()
        assertTrue("the purchase is Pro", store.state.value.isPro)
        assertEquals(setOf(GrantSource.PLAY_PURCHASE), store.state.value.sources)

        gateway.playFails = true
        store.refresh()
        assertTrue("a failed Play query must not revoke what the user owns", store.state.value.isPro)
        assertEquals(setOf(GrantSource.PLAY_PURCHASE), store.state.value.sources)
        assertFalse("and the state is settled, not left loading", store.state.value.loading)
    }

    @Test
    fun aPlayAnswerOfNoPurchaseStillRevokes() = runBlocking {
        val gateway = Gateway(owned = listOf(purchase))
        val store = EntitlementStore(gateway, serverSubscription = { null }, now = { 1_000L })
        store.refresh()
        assertTrue(store.state.value.isPro)

        // Play answered, and the answer is "nothing owned": a refund or a cancelled subscription.
        gateway.owned = emptyList()
        store.refresh()
        assertFalse("an answer is authoritative for its own source", store.state.value.isPro)
    }

    @Test
    fun aFailedServerReadKeepsTheServerGrant() = runBlocking {
        var serverFails = false
        val store = EntitlementStore(
            Gateway(),
            serverSubscription = {
                if (serverFails) throw IllegalStateException("firestore is not answering")
                ServerSubscription(active = true, expiresAtMillis = null, manualGrant = true)
            },
            now = { 1_000L },
        )
        store.refresh()
        assertEquals(setOf(GrantSource.MANUAL_GRANT), store.state.value.sources)

        serverFails = true
        store.refresh()
        assertTrue("a manual grant survives a failed read", store.state.value.isPro)
        assertEquals(setOf(GrantSource.MANUAL_GRANT), store.state.value.sources)
    }

    @Test
    fun aServerAnswerOfNotActiveStillRevokes() = runBlocking {
        var active = true
        val store = EntitlementStore(
            Gateway(),
            serverSubscription = { ServerSubscription(active = active) },
            now = { 1_000L },
        )
        store.refresh()
        assertTrue(store.state.value.isPro)
        active = false
        store.refresh()
        assertFalse(store.state.value.isPro)
    }

    @Test
    fun aKnownGrantOutranksAStalledPlayConnection() {
        val pro = EntitlementState(isPro = true, sources = setOf(GrantSource.SERVER_SUBSCRIPTION), loading = false)
        assertEquals(
            PaywallState.AlreadyPro,
            PaywallModel.state(pro, BillingAvailability.CONNECTING, emptyList()),
        )
        // Still loading is still loading: a spinner is honest until the first answer lands.
        assertEquals(
            PaywallState.Loading,
            PaywallModel.state(pro.copy(loading = true), BillingAvailability.CONNECTING, emptyList()),
        )
    }

    @Test
    fun aSignedOutBuyerIsRefusedBeforePlayTakesTheMoney() {
        assertFalse(ProBuyGate.signedIn(null, "a@b.c"))
        assertFalse(ProBuyGate.signedIn("uid", null))
        assertFalse(ProBuyGate.signedIn("uid", " "))
        assertTrue(ProBuyGate.signedIn("uid", "a@b.c"))
        var thrown: String? = null
        try {
            ProBuyGate.requireSignedIn(null, "a@b.c")
        } catch (e: IllegalStateException) {
            thrown = e.message
        }
        assertTrue("a signed-out purchase is refused, not carried to the verifier", thrown != null)
    }
}
