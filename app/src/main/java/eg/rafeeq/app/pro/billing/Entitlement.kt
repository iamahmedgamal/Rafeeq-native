package eg.rafeeq.app.pro.billing

import eg.rafeeq.app.i18n.ProTravelChrome

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Where a Pro grant came from. All three are legitimate in the single
 * Play version: a Play purchase, the server record the dashboard
 * writes (subscriptions/{uid}), and a manual/promo grant. The last
 * two are grants, not payment — no money moves outside Play.
 */
enum class GrantSource { PLAY_PURCHASE, SERVER_SUBSCRIPTION, MANUAL_GRANT }

data class ServerSubscription(
    val active: Boolean,
    /** Epoch millis; null = no expiry recorded (lifetime/manual). */
    val expiresAtMillis: Long? = null,
    val manualGrant: Boolean = false,
)

data class EntitlementState(
    val isPro: Boolean = false,
    val sources: Set<GrantSource> = emptySet(),
    val loading: Boolean = true,
) {
    companion object { val Free = EntitlementState(isPro = false, loading = false) }
}

object EntitlementResolver {
    /**
     * Pure merge: Pro if ANY source grants it. A Play purchase counts
     * while owned (Play is the authority for its own subscriptions);
     * a server record counts while active and unexpired. Nothing here
     * invents a grant: empty inputs = free.
     */
    fun resolve(
        owned: List<OwnedPurchase>,
        server: ServerSubscription?,
        nowMillis: Long,
        knownProductIds: List<String> = PlayBillingConfig.PRO_PRODUCT_IDS,
    ): EntitlementState {
        val sources = mutableSetOf<GrantSource>()
        if (owned.any { p -> p.productIds.any { it in knownProductIds } })
            sources += GrantSource.PLAY_PURCHASE
        if (server != null && server.active &&
            (server.expiresAtMillis == null || server.expiresAtMillis > nowMillis)
        ) {
            sources += if (server.manualGrant) GrantSource.MANUAL_GRANT
                       else GrantSource.SERVER_SUBSCRIPTION
        }
        return EntitlementState(
            isPro = sources.isNotEmpty(),
            sources = sources,
            loading = false,
        )
    }
}

/** Paywall screen state: products from Play, honest empty otherwise. */
sealed interface PaywallState {
    data object Loading : PaywallState
    data object AlreadyPro : PaywallState
    data class Products(val products: List<BillingProduct>) : PaywallState
    /** Billing unavailable or unconfigured: say so, show no price. */
    data class Unavailable(val reasonAr: String) : PaywallState
}

object PaywallModel {
    fun state(
        entitlement: EntitlementState,
        availability: BillingAvailability,
        products: List<BillingProduct>,
    ): PaywallState = when {
        entitlement.loading || availability == BillingAvailability.CONNECTING ->
            PaywallState.Loading
        entitlement.isPro -> PaywallState.AlreadyPro
        availability == BillingAvailability.NOT_CONFIGURED ->
            PaywallState.Unavailable(ProTravelChrome.tr("الاشتراك مش متاح دلوقتي — جرّب بعدين."))
        availability == BillingAvailability.UNAVAILABLE || products.isEmpty() ->
            PaywallState.Unavailable(ProTravelChrome.tr("الاشتراك في النسخة دي بيتم من جوجل بلاي. اتأكد إن النت شغال وإن حساب جوجل مسجل على الجهاز، وبعدين جرّب تاني. لو اشتركت قبل كده، استرجع مشترياتك من الزرار اللي تحت."))
        else -> PaywallState.Products(products)
    }
}

/**
 * Coordinates gateway + server record into one entitlement flow and
 * acknowledges unacknowledged purchases (Play refunds unacknowledged
 * purchases after 3 days, so this runs on every refresh).
 */
class EntitlementStore(
    private val gateway: BillingGateway,
    private val serverSubscription: suspend () -> ServerSubscription?,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    private val _state = MutableStateFlow(EntitlementState())
    val state: StateFlow<EntitlementState> = _state

    suspend fun refresh() {
        // A Play failure must still settle the state (the paywall sat on Loading
        // forever when refresh threw), and one un-acknowledgeable purchase must
        // not block the entitlement the rest of the evidence supports.
        val owned = try { gateway.queryOwnedPurchases() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { emptyList() }
        owned.filter { !it.acknowledged }.forEach { purchase ->
            try { gateway.acknowledge(purchase.purchaseToken) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { /* retried on the next refresh */ }
        }
        val server = try { serverSubscription() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { null }
        _state.value = EntitlementResolver.resolve(owned, server, now())
    }

    /** Restore purchases button: same refresh, Play is re-asked. */
    suspend fun restore() = refresh()
}
