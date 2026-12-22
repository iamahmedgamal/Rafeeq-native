package eg.rafeeq.app.pro.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.ProductDetailsResponseListener
import com.android.billingclient.api.QueryProductDetailsResult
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
 * Product IDs and prices are NOT invented in code: the three ids below are the
 * Play Console subscriptions; prices always come from ProductDetails at runtime.
 */
object PlayBillingConfig {
    /** The Play Console subscriptions, as published: monthly, quarterly (Egypt-only), and yearly. */
    val PRO_PRODUCT_IDS: List<String> = listOf(
        "rafeeq_pro_monthly",
        "rafeeq_pro_quarterly",
        "rafeeq_pro_yearly",
    )
    val isConfigured: Boolean
        get() = PRO_PRODUCT_IDS.isNotEmpty() && PRO_PRODUCT_IDS.none { it.startsWith("TODO_") }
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
)

/**
 * Switching plans (monthly <-> yearly) must replace the owned subscription,
 * not stack a second one beside it: Play only links the two when the flow
 * carries the old purchase token as a subscription update. Pure so the
 * choice is testable without a BillingClient.
 */
object SubscriptionUpgrade {
    /** The owned Pro token to replace when buying [productId], or null for a first purchase / same plan. */
    fun oldTokenToReplace(owned: List<OwnedPurchase>, productId: String): String? {
        if (owned.any { productId in it.productIds }) return null
        return owned.firstOrNull { purchase ->
            purchase.productIds.any { it in PlayBillingConfig.PRO_PRODUCT_IDS }
        }?.purchaseToken?.takeIf { it.isNotBlank() }
    }
}

sealed interface PurchaseOutcome {
    data class Success(val purchase: OwnedPurchase) : PurchaseOutcome
    /** Play accepted the order but the money has not landed (pending/cash payment):
     *  not a grant, and never announced as one. */
    data object Pending : PurchaseOutcome
    data object UserCancelled : PurchaseOutcome
    data class Failed(val responseCode: Int, val message: String) : PurchaseOutcome
}

/** Seam for tests: the real client and the fake share this surface. */
interface BillingGateway {
    val availability: StateFlow<BillingAvailability>
    suspend fun connect()
    suspend fun queryProducts(): List<BillingProduct>
    suspend fun launchPurchase(activity: Activity, productId: String, obfuscatedAccountId: String? = null): PurchaseOutcome
    suspend fun queryOwnedPurchases(): List<OwnedPurchase>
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
            result.responseCode == BillingClient.BillingResponseCode.OK && !purchases.isNullOrEmpty() -> {
                // enablePendingPurchases means OK can carry a PENDING purchase
                // (cash payment not yet made). Granting on that gave Pro away
                // before any money moved; only PURCHASED is a success.
                val bought = purchases.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                val pending = purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING }
                callback?.invoke(
                    when {
                        bought != null -> PurchaseOutcome.Success(bought.toOwned())
                        pending -> PurchaseOutcome.Pending
                        else -> PurchaseOutcome.Failed(result.responseCode, result.debugMessage)
                    }
                )
            }
            result.responseCode == BillingClient.BillingResponseCode.USER_CANCELED ->
                callback?.invoke(PurchaseOutcome.UserCancelled)
            else ->
                callback?.invoke(PurchaseOutcome.Failed(result.responseCode, result.debugMessage))
        }
    }

    // Play Billing Library 8 removed the no-argument enablePendingPurchases(). Pro is a subscription, so
    // the one-time-product flag is what that call used to mean (Google documents the two as equivalent);
    // prepaid plans are not sold here, so that flag stays off. Pending purchases stay enabled, which is
    // what the PENDING branch in purchasesListener above relies on.
    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(purchasesListener)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    /**
     * Closes the client and drops its listener (review, 22 Dec): a wall visit or a configuration change built a new
     * gateway and left the previous BillingClient connected with a live listener. Idempotent, safe to call twice.
     */
    fun endConnection() {
        runCatching { if (client.isReady) client.endConnection() }
        pendingPurchase = null
        productDetailsById = emptyMap()
    }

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
            // The listener is written out rather than passed as a lambda: this module compiles with Kotlin
            // 1.9 and the billing artifact is the Java one on purpose, so nothing here depends on Kotlin
            // metadata the library was built with.
            client.queryProductDetailsAsync(
                params,
                object : ProductDetailsResponseListener {
                    override fun onProductDetailsResponse(
                        result: BillingResult,
                        queried: QueryProductDetailsResult,
                    ) {
                        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                            if (cont.isActive) cont.resume(emptyList())
                            return
                        }
                        // PBL 8 answers with QueryProductDetailsResult instead of a bare list: the products
                        // Play replied for are productDetailsList, and one it could not fetch is reported
                        // beside them (unfetchedProductList) rather than failing the whole call. Prices
                        // still come only from here, never from code.
                        val details = queried.productDetailsList
                        productDetailsById = details.associateBy { it.productId }
                        val products = details.map { d ->
                            val offer = d.subscriptionOfferDetails?.firstOrNull()
                            val phase = offer?.pricingPhases?.pricingPhaseList?.lastOrNull()
                            BillingProduct(
                                productId = d.productId,
                                title = d.title,
                                formattedPrice = phase?.formattedPrice ?: "",
                                billingPeriodIso = phase?.billingPeriod,
                            )
                        }.filter { it.formattedPrice.isNotBlank() }
                        if (cont.isActive) cont.resume(products)
                    }
                }
            )
        }
    }

    override suspend fun launchPurchase(activity: Activity, productId: String, obfuscatedAccountId: String?): PurchaseOutcome {
        if (!PlayBillingConfig.isConfigured)
            return PurchaseOutcome.Failed(-1, "Play Billing not configured")
        // A second flow would overwrite pendingPurchase and leave the first
        // caller suspended forever.
        if (pendingPurchase != null)
            return PurchaseOutcome.Failed(-2, "A purchase is already in progress")
        connect()
        if (_availability.value != BillingAvailability.READY)
            return PurchaseOutcome.Failed(-3, "Play Billing unavailable")
        val details = productDetailsById[productId]
            ?: run { queryProducts(); productDetailsById[productId] }
            ?: return PurchaseOutcome.Failed(-1, "Product not found: $productId")
        val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
            ?: return PurchaseOutcome.Failed(-1, "No offer for $productId")
        // Plan switch: link the owned subscription so Play replaces it
        // (prorated) instead of billing both plans side by side.
        val oldToken = SubscriptionUpgrade.oldTokenToReplace(queryOwnedPurchases(), productId)
        return suspendCancellableCoroutine { cont ->
            pendingPurchase = { outcome -> if (cont.isActive) cont.resume(outcome) }
            cont.invokeOnCancellation { pendingPurchase = null }
            val builder = BillingFlowParams.newBuilder()
                .apply {
                    if (!obfuscatedAccountId.isNullOrBlank()) {
                        setObfuscatedAccountId(obfuscatedAccountId)
                    }
                }
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(details)
                            .setOfferToken(offerToken)
                            .build()
                    )
                )
            if (oldToken != null) {
                builder.setSubscriptionUpdateParams(
                    BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                        .setOldPurchaseToken(oldToken)
                        .setSubscriptionReplacementMode(
                            BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITH_TIME_PRORATION
                        )
                        .build()
                )
            }
            val flowParams = builder.build()
            val result = client.launchBillingFlow(activity, flowParams)
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                pendingPurchase = null
                if (cont.isActive) cont.resume(
                    PurchaseOutcome.Failed(result.responseCode, result.debugMessage)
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
    )
}
