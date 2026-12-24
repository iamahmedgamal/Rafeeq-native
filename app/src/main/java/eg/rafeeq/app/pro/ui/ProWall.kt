package eg.rafeeq.app.pro.ui

import eg.rafeeq.app.i18n.ProTravelChrome

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.pro.PlayBilling
import eg.rafeeq.app.pro.PlayPlan
import eg.rafeeq.app.pro.billing.HttpPlayVerifier
import eg.rafeeq.app.pro.billing.PlayBillingGateway
import eg.rafeeq.app.pro.billing.PurchaseOutcome
import eg.rafeeq.app.ui.kit.rememberProState

/** Adapter: the wall sells through the same Play gateway as the paywall, never a dead card. */
// internal, not private (main, 24 Dec): the account screen's SubscriptionCard is the second place a Play purchase
// can start, and it was mounted with NoPlayBilling - so the card told a Play user the subscription was not open.
internal class WallPlayBilling(
    private val gateway: PlayBillingGateway,
    private val verifier: HttpPlayVerifier,
    private val accountId: () -> String?,
    private val signedIn: () -> Boolean,
    private val activity: () -> Activity?,
) : PlayBilling {
    override val available: Boolean get() = eg.rafeeq.app.BuildConfig.PLAY_BUILD
    override suspend fun loadPlans(): List<PlayPlan> =
        gateway.queryProducts().map { PlayPlan(it.productId, it.productId, it.formattedPrice) }
    override suspend fun buy(plan: PlayPlan): String? {
        // Before the sheet, not after it (review, 22 Dec): the verifier used to refuse a signed-out buyer after Play
        // had already charged them. Nothing is opened for an account the server cannot bind the purchase to.
        if (!signedIn()) throw IllegalStateException(eg.rafeeq.app.pro.billing.ProBuyGate.SIGNED_OUT_MESSAGE_AR)
        val act = activity() ?: throw IllegalStateException(ProTravelChrome.tr("تعذر فتح الدفع دلوقتي"))
        return when (val outcome = gateway.launchPurchase(act, plan.productId, accountId())) {
            is PurchaseOutcome.Success -> {
                val verified = verifier.verify(outcome.purchase.purchaseToken, plan.productId)
                // Server acknowledges via Play Developer API first; client ack is only a safety fallback.
                if (verified.ackPending && !outcome.purchase.acknowledged) {
                    try { gateway.acknowledge(outcome.purchase.purchaseToken) } catch (_: Exception) { }
                }
                verified.expiresAt
            }
            // Pending is not activated: the card shows the still-confirming line.
            PurchaseOutcome.Pending -> throw IllegalStateException(
                ProTravelChrome.tr("الشراء تم، ولسه بنأكد التفعيل — دوس «استرجاع المشتريات» لو ما ظهرش.")
            )
            PurchaseOutcome.UserCancelled -> throw IllegalStateException(ProTravelChrome.tr("العملية اتلغت"))
            is PurchaseOutcome.Failed -> throw IllegalStateException(ProTravelChrome.tr("تعذر إتمام الشراء دلوقتي"))
        }
    }
    override suspend fun restore(): String? {
        val owned = gateway.queryOwnedPurchases().firstOrNull { purchase ->
            purchase.productIds.any { it in eg.rafeeq.app.pro.billing.PlayBillingConfig.PRO_PRODUCT_IDS }
        } ?: return null
        val productId = owned.productIds.firstOrNull { it in eg.rafeeq.app.pro.billing.PlayBillingConfig.PRO_PRODUCT_IDS }
        val verified = verifier.verify(owned.purchaseToken, productId)
        if (verified.ackPending && !owned.acknowledged) {
            try { gateway.acknowledge(owned.purchaseToken) } catch (_: Exception) { }
        }
        return verified.expiresAt
    }
}

@Composable
fun ProWall(services: AppServices, title: String, description: String) {
    val state = rememberProState(services)
    val request = rememberProRequest(services)
    val context = LocalContext.current
    // The Activity comes from LocalHostActivity first: LocalContext is a configuration context here, so the old
    // context walk returned null and `buy` threw «تعذر فتح الدفع دلوقتي» instead of opening Play billing.
    val host = eg.rafeeq.app.ui.theme.LocalHostActivity.current
    // One gateway per wall, closed when the wall goes (review, 22 Dec): the client and its listener used to outlive
    // every visit and configuration change.
    val gateway = remember(context, host) {
        if (!eg.rafeeq.app.BuildConfig.PLAY_BUILD) null else PlayBillingGateway(context)
    }
    androidx.compose.runtime.DisposableEffect(gateway) {
        onDispose { gateway?.endConnection() }
    }
    val billing = remember(context, host) {
        if (!eg.rafeeq.app.BuildConfig.PLAY_BUILD) eg.rafeeq.app.pro.NoPlayBilling
        else WallPlayBilling(
            gateway = gateway!!,
            verifier = HttpPlayVerifier(services.http, services.auth),
            accountId = { services.auth.user?.uid },
            signedIn = { eg.rafeeq.app.pro.billing.ProBuyGate.signedIn(services.auth.user?.uid, services.auth.user?.email) },
            activity = { resolveHostActivity(host, context) },
        )
    }
    LaunchedEffect(state.resolved) { if (!state.pro && !eg.rafeeq.app.BuildConfig.PLAY_BUILD) request.load() }
    ProGate(
        isPro = state.pro,
        loading = !state.resolved,
        title = title,
        description = description,
        subscriptionCard = {
            SubscriptionCard(
                status = null, loading = false, viaFamily = false, startExpanded = true,
                billing = billing,
                promo = remember { eg.rafeeq.app.pro.HttpPromoRedeemer(services.http, services.auth) },
                manualAvailable = !eg.rafeeq.app.BuildConfig.PLAY_BUILD,
                manualPro = {
                    if (!eg.rafeeq.app.BuildConfig.PLAY_BUILD) ManualProBlock(
                        config = request.config, busy = request.busy, result = request.result, sent = request.sent,
                        onOpen = request.openUrl, onSubmit = request.submit,
                    )
                },
            )
        },
        content = { },
    )
}
