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
import eg.rafeeq.app.pro.billing.PlayBillingGateway
import eg.rafeeq.app.pro.billing.PurchaseOutcome
import eg.rafeeq.app.ui.kit.rememberProState

/** Adapter: the wall sells through the same Play gateway as the paywall, never a dead card. */
private class WallPlayBilling(
    private val gateway: PlayBillingGateway,
    private val activity: () -> Activity?,
) : PlayBilling {
    override val available: Boolean get() = eg.rafeeq.app.BuildConfig.PLAY_BUILD
    override suspend fun loadPlans(): List<PlayPlan> =
        gateway.queryProducts().map { PlayPlan(it.productId, it.productId, it.formattedPrice) }
    override suspend fun buy(plan: PlayPlan): String? {
        val act = activity() ?: throw IllegalStateException(ProTravelChrome.tr("تعذر فتح الدفع دلوقتي"))
        return when (val outcome = gateway.launchPurchase(act, plan.productId)) {
            is PurchaseOutcome.Success -> {
                if (!outcome.purchase.acknowledged) gateway.acknowledge(outcome.purchase.purchaseToken)
                null
            }
            // Pending is not activated: the card shows the still-confirming line.
            PurchaseOutcome.Pending -> throw IllegalStateException(
                ProTravelChrome.tr("الشراء تم، ولسه بنأكد التفعيل — دوس «استرجاع المشتريات» لو ما ظهرش.")
            )
            PurchaseOutcome.UserCancelled -> throw IllegalStateException(ProTravelChrome.tr("العملية اتلغت"))
            is PurchaseOutcome.Failed -> throw IllegalStateException(ProTravelChrome.tr("تعذر إتمام الشراء دلوقتي"))
        }
    }
    override suspend fun restore(): String? =
        if (gateway.queryOwnedPurchases().any { purchase ->
                purchase.productIds.any { it in eg.rafeeq.app.pro.billing.PlayBillingConfig.PRO_PRODUCT_IDS }
            }
        ) "" else null
}

@Composable
fun ProWall(services: AppServices, title: String, description: String) {
    val state = rememberProState(services)
    val request = rememberProRequest(services)
    val context = LocalContext.current
    // The Activity comes from LocalHostActivity first: LocalContext is a configuration context here, so the old
    // context walk returned null and `buy` threw «تعذر فتح الدفع دلوقتي» instead of opening Play billing.
    val host = eg.rafeeq.app.ui.theme.LocalHostActivity.current
    val billing = remember(context, host) {
        if (!eg.rafeeq.app.BuildConfig.PLAY_BUILD) eg.rafeeq.app.pro.NoPlayBilling
        else WallPlayBilling(PlayBillingGateway(context)) { resolveHostActivity(host, context) }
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
