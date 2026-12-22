package eg.rafeeq.app.pro.billing

import eg.rafeeq.app.i18n.ProTravelChrome

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
        entitlement.loading -> PaywallState.Loading
        // A known grant outranks Play's connection state (review, 22 Dec): a stalled Play connection used to put a
        // spinner in front of a user who is already Pro through the server record or a manual grant.
        entitlement.isPro -> PaywallState.AlreadyPro
        availability == BillingAvailability.CONNECTING -> PaywallState.Loading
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

    // One refresh at a time (review, 22 Dec): the launch refresh could land after a restore or a post-purchase
    // refresh and write Free over the Pro it had just proved. Serialised, the last write is the latest answer.
    private val refreshLock = Mutex()

    suspend fun refresh() {
        refreshLock.withLock { refreshNow() }
    }

    private suspend fun refreshNow() {
        // A Play failure must still settle the state (the paywall sat on Loading
        // forever when refresh threw), and one un-acknowledgeable purchase must
        // not block the entitlement the rest of the evidence supports.
        var playAnswered = true
        val owned = try { gateway.queryOwnedPurchases() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { playAnswered = false; emptyList() }
        owned.filter { !it.acknowledged }.forEach { purchase ->
            try { gateway.acknowledge(purchase.purchaseToken) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { /* retried on the next refresh */ }
        }
        var serverAnswered = true
        val server = try { serverSubscription() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { serverAnswered = false; null }
        val resolved = EntitlementResolver.resolve(owned, server, now())
        // "Could not ask" is not "no purchase" (review, 22 Dec): a source that failed to answer keeps the grant it
        // had, so a paying user on a flaky connection is not locked out of what they already own, and the paywall
        // does not offer them a second purchase of it. A source that did answer is authoritative for itself.
        val kept = _state.value.sources.filter { source ->
            when (source) {
                GrantSource.PLAY_PURCHASE -> !playAnswered
                GrantSource.SERVER_SUBSCRIPTION, GrantSource.MANUAL_GRANT -> !serverAnswered
            }
        }
        val sources = resolved.sources + kept
        _state.value = EntitlementState(isPro = sources.isNotEmpty(), sources = sources, loading = false)
    }

    /** Restore purchases button: same refresh, Play is re-asked. */
    suspend fun restore() = refresh()
}
