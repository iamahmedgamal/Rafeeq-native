package eg.rafeeq.app.pro.billing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Where a Pro grant came from. All three are legitimate in the single
 * Play version: a Play purchase, the server record the dashboard
 * writes (subscriptions/{uid}), and a manual/promo grant. The last
 * two are grants, not payment — no money moves outside Play.
 *
 * Every one of them is read from the server record. Play ownership on the device is never a
 * source by itself: it only says there is a token the server has not confirmed yet.
 */
enum class GrantSource { PLAY_PURCHASE, SERVER_SUBSCRIPTION, MANUAL_GRANT }

data class ServerSubscription(
    val active: Boolean,
    /** Epoch millis; null = no expiry recorded (lifetime/manual). */
    val expiresAtMillis: Long? = null,
    val manualGrant: Boolean = false,
    /** The server record says a Google Play purchase it verified is what grants this. */
    val playBacked: Boolean = false,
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
    /**
     * Set when this device owns a purchase the server did not confirm (bound to another account, product not allowed,
     * or the server could not be reached). Shown instead of a silent "not pro".
     */
    val verifyNoteAr: String? = null,
) {
    companion object { val Free = EntitlementState(isPro = false, loading = false) }
}

object EntitlementResolver {
    /**
     * Pure merge of the server record. Pro while the server says active and unexpired; nothing here invents a grant,
     * and nothing here reads the device's Play ownership: a token the server has not verified is not an entitlement.
     */
    fun resolve(
        server: ServerSubscription?,
        nowMillis: Long,
        ownershipKnown: Boolean = true,
    ): EntitlementState {
        val sources = mutableSetOf<GrantSource>()
        if (server != null && server.active &&
            (server.expiresAtMillis == null || server.expiresAtMillis > nowMillis)
        ) {
            sources += when {
                server.manualGrant -> GrantSource.MANUAL_GRANT
                server.playBacked -> GrantSource.PLAY_PURCHASE
                else -> GrantSource.SERVER_SUBSCRIPTION
            }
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
        // Two different failures, two different sentences. The old copy said "check your network" for both, which sent
        // a person with a working connection looking in the wrong place: the usual cause is that Play itself is missing
        // or has no account on this device, not that the internet is down.
        availability == BillingAvailability.UNAVAILABLE ->
            PaywallState.Unavailable("متجر جوجل بلاي مش متاح على الجهاز ده. سجّل دخولك على Play، وبعدها جرّب تاني.")
        products.isEmpty() ->
            PaywallState.Unavailable("مفيش خطط متاحة لحسابك على Play دلوقتي. لو المفروض تشوف خطط، كلّم الدعم.")
        // Before any price is offered: without knowing what Play says this account owns, a buy button could sell a
        // second subscription. The screen offers retry, restore and the store's own subscription management instead.
        !entitlement.ownershipKnown -> PaywallState.OwnershipUnavailable
        else -> PaywallState.Products(products)
    }
}

/**
 * One entitlement flow: the device hands its purchase tokens to the server, and the server
 * decides.
 *
 * A Play purchase is not Pro until the server has verified the token with Google, bound it to the
 * signed-in Rafeeq account, and written `subscriptions/{uid}`. The app then reads that record like
 * every other screen does, so the paywall and the rest of the app cannot disagree.
 *
 * The device does not acknowledge. Acknowledging before verification closes Google's refund window
 * on a purchase the server may still refuse; the server acknowledges after it has verified, and
 * its hourly retry covers a purchase whose acknowledgement failed.
 */
class EntitlementStore(
    private val gateway: BillingGateway,
    private val verifyPurchase: suspend (OwnedPurchase) -> VerifyResult,
    private val serverSubscription: suspend () -> ServerSubscription?,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    private val _state = MutableStateFlow(EntitlementState())
    val state: StateFlow<EntitlementState> = _state

    suspend fun refresh() {
        val owned = runCatching { gateway.queryOwnedPurchases() }.getOrDefault(emptyList())
            .filter { p -> p.productIds.any { it in PlayBillingConfig.PRO_PRODUCT_IDS } }
        val before = runCatching { serverSubscription() }.getOrNull()
        val alreadyPro = before.isActive(now())
        var note: String? = null
        for (p in owned) {
            // A verified, acknowledged purchase whose entitlement is already live needs no new call. Everything else is
            // handed over: a renewal's fresh token is unacknowledged, and a device with no live entitlement may be
            // recovering a grant the server lost.
            if (p.acknowledged && alreadyPro) continue
            val result = runCatching { verifyPurchase(p) }
                .getOrElse { VerifyResult.Unreachable(UNREACHABLE_AR) }
            when (result) {
                VerifyResult.Verified, VerifyResult.Pending -> Unit
                is VerifyResult.Rejected -> note = result.messageAr
                is VerifyResult.Unreachable -> if (!alreadyPro) note = result.messageAr
            }
        }
        val server = runCatching { serverSubscription() }.getOrNull()
        val resolved = EntitlementResolver.resolve(server, now())
        _state.value = resolved.copy(verifyNoteAr = if (resolved.isPro) null else note)
    }

    /** Restore purchases button: same refresh, Play is re-asked and every token re-verified. */
    suspend fun restore() = refresh()

    private companion object {
        const val UNREACHABLE_AR =
            "معرفناش نتأكد من الاشتراك دلوقتي. لو دفعت بالفعل، جرّب «استعادة المشتريات» بعد شوية."
    }
}

private fun ServerSubscription?.isActive(nowMillis: Long): Boolean =
    this != null && active && (expiresAtMillis == null || expiresAtMillis > nowMillis)
