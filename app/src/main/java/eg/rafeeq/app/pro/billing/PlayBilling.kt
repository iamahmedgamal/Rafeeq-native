package eg.rafeeq.app.pro.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Play Billing for the single Play version. Pro is sold ONLY through
 * Google Play here; there is no manual-payment path in this binary
 * (the transition website build is a separate build). Manual
 * activation and promo codes remain allowed because they GRANT
 * access server-side (subscriptions/{uid}) — they are not payment.
 *
 * Product IDs and prices are NOT invented in code: the two ids below are the
 * Play Console subscriptions (both Active, one base plan each), and prices
 * always come from ProductDetails at runtime.
 */
object PlayBillingConfig {
    /** The Play Console subscriptions, as published: rafeeq_pro_monthly and rafeeq_pro_yearly. */
    val PRO_PRODUCT_IDS: List<String> = listOf(
        "rafeeq_pro_monthly",
        "rafeeq_pro_yearly",
        // The three-month plan, inactive in the Console until it is activated. Play answers no details for an inactive
        // product, so listing it here adds nothing to the screen until it is live; it only means the build that ships
        // with it already knows the product and its term.
        "rafeeq_pro_quarterly",
    )
    /**
     * The base plan each product sells, as the Play Console names it (verified from the Console, not from a guess):
     * both products are active, auto-renewing, with one active base plan apiece. A product missing here is not
     * offerable, so it is never sold on whichever offer Play happened to list first. See [PlayOfferPick].
     */
    val PRO_BASE_PLANS: Map<String, String> = mapOf(
        "rafeeq_pro_monthly" to "monthly",
        "rafeeq_pro_yearly" to "yearly",
        "rafeeq_pro_quarterly" to "quarterly",
    )
    val isConfigured: Boolean
        get() = PRO_PRODUCT_IDS.isNotEmpty() && PRO_PRODUCT_IDS.none { it.startsWith("TODO_") }

    /**
     * Every product has its base plan confirmed from the Console. Until it does, a product is not offered: there is no
     * offer to launch that we can say is the term the person is buying.
     */
    val offersConfirmed: Boolean
        get() = PRO_PRODUCT_IDS.all { !PRO_BASE_PLANS[it].isNullOrBlank() }
}

enum class BillingAvailability { CONNECTING, READY, UNAVAILABLE, NOT_CONFIGURED }

data class BillingProduct(
    val productId: String,
    val title: String,
    /** Formatted price from Play, e.g. "EGP 49.99". Never hardcoded. */
    val formattedPrice: String,
    val billingPeriodIso: String?,
)

data class OwnedPurchase(
    val productIds: List<String>,
    val purchaseToken: String,
    val acknowledged: Boolean,
    val autoRenewing: Boolean,
    /** Play has the purchase but has not settled it yet. Not a grant, but it does own the slot. */
    val pending: Boolean = false,
)

sealed interface PurchaseOutcome {
    data class Success(val purchase: OwnedPurchase) : PurchaseOutcome
    data object UserCancelled : PurchaseOutcome
    data class Failed(val responseCode: Int, val message: String) : PurchaseOutcome
    /** Play already has a subscription for this account. A second purchase would bill twice, so it is never launched. */
    data class AlreadyOwned(val productIds: List<String>) : PurchaseOutcome
}

/** Seam for tests: the real client and the fake share this surface. */
interface BillingGateway {
    val availability: StateFlow<BillingAvailability>
    suspend fun connect()
    suspend fun queryProducts(): List<BillingProduct>
    suspend fun launchPurchase(activity: Activity, productId: String): PurchaseOutcome
    suspend fun queryOwnedPurchases(): List<OwnedPurchase>
    /**
     * The same query, but null when Play could not answer. An unreadable ownership is not "owns nothing": a subscriber
     * whose read failed must not be shown a buy button.
     */
    suspend fun queryOwnedPurchasesOrNull(): List<OwnedPurchase>? = queryOwnedPurchases()
    suspend fun acknowledge(purchaseToken: String): Boolean
}

class PlayBillingGateway(context: Context) : BillingGateway {

    private val _availability = MutableStateFlow(
        if (PlayBillingConfig.isConfigured) BillingAvailability.CONNECTING
        else BillingAvailability.NOT_CONFIGURED
    )
    override val availability: StateFlow<BillingAvailability> = _availability

    private var pendingPurchase: ((PurchaseOutcome) -> Unit)? = null
    private var productDetailsById: Map<String, ProductDetails> = emptyMap()

    private val purchasesListener = PurchasesUpdatedListener { result, purchases ->
        val callback = pendingPurchase
        pendingPurchase = null
        when {
            result.responseCode == BillingClient.BillingResponseCode.OK && !purchases.isNullOrEmpty() ->
                callback?.invoke(PurchaseOutcome.Success(purchases.first().toOwned()))
            result.responseCode == BillingClient.BillingResponseCode.USER_CANCELED ->
                callback?.invoke(PurchaseOutcome.UserCancelled)
            else ->
                callback?.invoke(PurchaseOutcome.Failed(result.responseCode, result.debugMessage))
        }
    }

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(purchasesListener)
        .enablePendingPurchases()
        .build()

    override suspend fun connect() {
        if (!PlayBillingConfig.isConfigured) {
            _availability.value = BillingAvailability.NOT_CONFIGURED
            return
        }
        if (client.isReady) {
            _availability.value = BillingAvailability.READY
            return
        }
        suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    _availability.value =
                        if (result.responseCode == BillingClient.BillingResponseCode.OK)
                            BillingAvailability.READY else BillingAvailability.UNAVAILABLE
                    if (cont.isActive) cont.resume(Unit)
                }
                override fun onBillingServiceDisconnected() {
                    // Next connect()/query retries; never spin here.
                    _availability.value = BillingAvailability.UNAVAILABLE
                    if (cont.isActive) cont.resume(Unit)
                }
            })
        }
    }

    override suspend fun queryProducts(): List<BillingProduct> {
        if (!PlayBillingConfig.isConfigured) return emptyList()
        connect()
        if (_availability.value != BillingAvailability.READY) return emptyList()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                PlayBillingConfig.PRO_PRODUCT_IDS.map { id ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(id)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                }
            ).build()
        return suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(params) { result, details ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    if (cont.isActive) cont.resume(emptyList())
                    return@queryProductDetailsAsync
                }
                productDetailsById = details.associateBy { it.productId }
                val products = details.mapNotNull { d ->
                    // The offer is chosen, not assumed: see PlayOfferPick. A product whose offer cannot be pinned down
                    // is left out of the list rather than sold on whichever offer Play listed first.
                    val choice = PlayOfferPick.pick(offersOf(d), PlayBillingConfig.PRO_BASE_PLANS[d.productId])
                        ?: return@mapNotNull null
                    BillingProduct(
                        productId = d.productId,
                        title = d.title,
                        formattedPrice = choice.formattedPrice,
                        billingPeriodIso = choice.billingPeriodIso,
                    )
                }.filter { it.formattedPrice.isNotBlank() }
                if (cont.isActive) cont.resume(products)
            }
        }
    }

    override suspend fun launchPurchase(activity: Activity, productId: String): PurchaseOutcome {
        if (!PlayBillingConfig.isConfigured)
            return PurchaseOutcome.Failed(-1, "Play Billing not configured")
        val details = productDetailsById[productId]
            ?: run { queryProducts(); productDetailsById[productId] }
            ?: return PurchaseOutcome.Failed(-1, "Product not found: $productId")
        val choice = PlayOfferPick.pick(offersOf(details), PlayBillingConfig.PRO_BASE_PLANS[productId])
            ?: return PurchaseOutcome.Failed(-1, "No single offer for $productId")
        // A subscription this account already owns is not bought again: Play would either refuse the flow or, when the
        // plans sit in different subscription groups, bill a second one. Ownership that cannot be read blocks the
        // purchase too, because "unreadable" is not "none".
        val owned = queryOwnedPurchasesOrNull()
            ?: return PurchaseOutcome.Failed(-1, "Ownership unreadable")
        val existing = owned.filter { p -> p.productIds.any { it in PlayBillingConfig.PRO_PRODUCT_IDS } }
        if (existing.isNotEmpty()) return PurchaseOutcome.AlreadyOwned(existing.flatMap { it.productIds }.distinct())
        val offerToken = choice.offerToken
        return suspendCancellableCoroutine { cont ->
            pendingPurchase = { outcome -> if (cont.isActive) cont.resume(outcome) }
            val flowParams = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(details)
                            .setOfferToken(offerToken)
                            .build()
                    )
                ).build()
            val result = client.launchBillingFlow(activity, flowParams)
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                pendingPurchase = null
                if (cont.isActive) cont.resume(
                    PurchaseOutcome.Failed(result.responseCode, result.debugMessage)
                )
            }
        }
    }

    /** Restore: everything Play says this account owns, right now. Null when Play could not answer. */
    override suspend fun queryOwnedPurchasesOrNull(): List<OwnedPurchase>? {
        if (!PlayBillingConfig.isConfigured) return null
        connect()
        if (_availability.value != BillingAvailability.READY) return null
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS).build()
        return suspendCancellableCoroutine { cont ->
            client.queryPurchasesAsync(params) { result, purchases ->
                if (cont.isActive) cont.resume(
                    if (result.responseCode == BillingClient.BillingResponseCode.OK)
                        purchases.filter {
                            it.purchaseState == Purchase.PurchaseState.PURCHASED ||
                                it.purchaseState == Purchase.PurchaseState.PENDING
                        }.map { it.toOwned() }
                    else null
                )
            }
        }
    }

    /** Restore: everything Play says this account owns, right now. */
    override suspend fun queryOwnedPurchases(): List<OwnedPurchase> {
        if (!PlayBillingConfig.isConfigured) return emptyList()
        connect()
        if (_availability.value != BillingAvailability.READY) return emptyList()
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS).build()
        return suspendCancellableCoroutine { cont ->
            client.queryPurchasesAsync(params) { result, purchases ->
                val owned = if (result.responseCode == BillingClient.BillingResponseCode.OK)
                    purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                        .map { it.toOwned() }
                else emptyList()
                if (cont.isActive) cont.resume(owned)
            }
        }
    }

    /** Play's offers for a product, reduced to what the choice needs. */
    private fun offersOf(details: ProductDetails): List<OfferInfo> =
        (details.subscriptionOfferDetails ?: emptyList()).map { offer ->
            val phases = offer.pricingPhases?.pricingPhaseList ?: emptyList()
            val last = phases.lastOrNull()
            OfferInfo(
                basePlanId = offer.basePlanId ?: "",
                offerToken = offer.offerToken ?: "",
                billingPeriodIso = last?.billingPeriod,
                formattedPrice = last?.formattedPrice ?: "",
                autoRenewing = last?.recurrenceMode == ProductDetails.RecurrenceMode.INFINITE_RECURRING,
            )
        }.filter { it.offerToken.isNotEmpty() }

    override suspend fun acknowledge(purchaseToken: String): Boolean =
        suspendCancellableCoroutine { cont ->
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchaseToken).build()
            client.acknowledgePurchase(params) { result ->
                if (cont.isActive) cont.resume(
                    result.responseCode == BillingClient.BillingResponseCode.OK
                )
            }
        }

    private fun Purchase.toOwned() = OwnedPurchase(
        productIds = products,
        purchaseToken = purchaseToken,
        acknowledged = isAcknowledged,
        autoRenewing = isAutoRenewing,
        pending = purchaseState == Purchase.PurchaseState.PENDING,
    )
}
