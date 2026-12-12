package eg.rafeeq.app.pro.billing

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
    /**
     * Whether Play could be asked at all. False is not "owns nothing": a purchase button must not open on an
     * unreadable ownership, because a subscriber whose read failed would be buying a second subscription.
     */
    val ownershipKnown: Boolean = true,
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
        ownershipKnown: Boolean = true,
    ): EntitlementState {
        val sources = mutableSetOf<GrantSource>()
        // A pending purchase has not been charged yet, so it grants nothing; it is still counted as ownership by the
        // purchase guard, which is where a second subscription would come from.
        if (owned.any { p -> !p.pending && p.productIds.any { it in knownProductIds } })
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
            ownershipKnown = ownershipKnown,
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
    /**
     * Play could not say what this account owns. No price and no buy button: the screen offers retry, restore and the
     * store's own subscription management instead of a purchase that might be a second one.
     */
    data object OwnershipUnavailable : PaywallState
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
            PaywallState.Unavailable("الاشتراك مش متاح دلوقتي — جرّب بعدين.")
        availability == BillingAvailability.UNAVAILABLE || products.isEmpty() ->
            PaywallState.Unavailable("مش قادرين نوصل لمتجر جوجل بلاي دلوقتي — اتأكد من النت وجرّب تاني.")
        // Before any price is offered: without knowing what Play says this account owns, a buy button could sell a
        // second subscription. The screen offers retry, restore and the store's own subscription management instead.
        !entitlement.ownershipKnown -> PaywallState.OwnershipUnavailable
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
        // Null means Play could not be asked. The server record is not a substitute: a manual grant or a stale row is
        // not evidence that there is no Play subscription, so the state says the ownership is unknown.
        val read = gateway.queryOwnedPurchasesOrNull()
        val owned = read.orEmpty()
        owned.filter { !it.acknowledged && !it.pending }
            .forEach { gateway.acknowledge(it.purchaseToken) }
        val server = runCatching { serverSubscription() }.getOrNull()
        _state.value = EntitlementResolver.resolve(owned, server, now(), ownershipKnown = read != null)
    }

    /** Restore purchases button: same refresh, Play is re-asked. */
    suspend fun restore() = refresh()
}
