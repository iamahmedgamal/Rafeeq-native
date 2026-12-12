package eg.rafeeq.app.pro.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import eg.rafeeq.app.pro.billing.BillingGateway
import eg.rafeeq.app.pro.billing.BillingProduct
import eg.rafeeq.app.pro.billing.PlayBillingConfig
import eg.rafeeq.app.pro.billing.EntitlementState
import eg.rafeeq.app.pro.billing.EntitlementStore
import eg.rafeeq.app.pro.billing.GrantSource
import eg.rafeeq.app.pro.billing.PaywallModel
import eg.rafeeq.app.pro.billing.PaywallState
import eg.rafeeq.app.pro.billing.PurchaseOutcome
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp

/**
 * Pro paywall for the single Play version. Prices come from Google
 * Play at open (ProductDetails via [BillingGateway.queryProducts]) —
 * nothing is written in code. While product IDs are placeholders or
 * Play is unreachable, the screen says so honestly and shows no
 * price. Entitlement is read from [EntitlementStore] (Play purchase
 * + server subscription + manual/promo grant), never a fixed string.
 * «Pro» stays in English everywhere.
 */

/** Pure labels/messages for the paywall; unit-tested without a device. */
object ProPaywallCopy {

    /** ISO-8601 billing period from Play -> Arabic label. Unknown = null, never guessed. */
    fun periodLabelAr(iso: String?): String? = when (iso) {
        "P1W" -> "أسبوعي"
        "P1M" -> "شهري"
        "P3M" -> "كل 3 شهور"
        "P6M" -> "كل 6 شهور"
        "P1Y" -> "سنوي"
        else -> null
    }

    fun sourceLabelAr(source: GrantSource): String = when (source) {
        GrantSource.PLAY_PURCHASE -> "اشتراكك شغال من جوجل بلاي."
        GrantSource.SERVER_SUBSCRIPTION -> "اشتراكك مفعّل على حسابك."
        GrantSource.MANUAL_GRANT -> "Pro مفعّل على حسابك من الإدارة."
    }

    /** What to tell the user after a purchase attempt. Cancel is silent (null). */
    fun outcomeMessageAr(outcome: PurchaseOutcome, nowPro: Boolean): String? = when (outcome) {
        is PurchaseOutcome.Success ->
            if (nowPro) "تمام، Pro بقى شغال على حسابك."
            else "الشراء تم، ولسه بنأكد التفعيل — دوس «استرجاع المشتريات» لو ما ظهرش."
        PurchaseOutcome.UserCancelled -> null
        is PurchaseOutcome.Failed ->
            "الشراء ما كملش. اتأكد من وسيلة الدفع في جوجل بلاي وجرّب تاني."
        is PurchaseOutcome.AlreadyOwned ->
            "عندك اشتراك شغال على جوجل بلاي بالفعل، فمش هنفتح شراء تاني. تقدر تدير الاشتراك من إعدادات جوجل بلاي."
    }

    /** The store's own subscription management page: where a term is changed or cancelled, outside this app. */
    const val MANAGE_SUBSCRIPTION_URL =
        "https://play.google.com/store/account/subscriptions?package=eg.rafeeq.app"
    const val OWNERSHIP_UNKNOWN_AR =
        "مش قادرين نتأكد من اشتراكك على جوجل بلاي دلوقتي، فمش هنفتح شراء جديد. جرّب تاني، أو استرجع مشترياتك، أو دير اشتراكك من جوجل بلاي."

    fun restoreMessageAr(nowPro: Boolean): String =
        if (nowPro) "لقينا اشتراكك، Pro شغال."
        else "ما لقيناش اشتراك شغال على حساب جوجل بلاي ده."
}

/**
 * Screen logic behind a seam: the composable supplies the Activity
 * launch, tests supply a fake. Products are re-queried on every open
 * so prices are always Play's current ones.
 */
class ProPaywallController(
    private val gateway: BillingGateway,
    private val store: EntitlementStore,
) {
    private val _products = MutableStateFlow<List<BillingProduct>>(emptyList())
    val products: StateFlow<List<BillingProduct>> = _products

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private val _messageAr = MutableStateFlow<String?>(null)
    val messageAr: StateFlow<String?> = _messageAr

    val entitlement: StateFlow<EntitlementState> = store.state
    val availability = gateway.availability

    fun paywallState(): PaywallState =
        PaywallModel.state(store.state.value, gateway.availability.value, _products.value)

    suspend fun load() {
        _busy.value = true
        try {
            gateway.connect()
            _products.value = gateway.queryProducts()
            // An empty list with confirmed ids means the offers could not be pinned to a base plan: say that, instead
            // of the store-unreachable sentence, which would send someone to check their connection for nothing.
            if (_products.value.isEmpty() && PlayBillingConfig.isConfigured && !PlayBillingConfig.offersConfirmed) {
                _messageAr.value = "الباقات محتاجة تأكيد خطة المتجر قبل ما نقدر نعرض سعر أو نفتح شراء."
            }
            store.refresh()
        } finally {
            _busy.value = false
        }
    }

    suspend fun buy(
        product: BillingProduct,
        launch: suspend (BillingProduct) -> PurchaseOutcome,
    ) {
        if (_busy.value) return
        _busy.value = true
        try {
            val outcome = launch(product)
            if (outcome is PurchaseOutcome.Success) store.refresh()
            _messageAr.value =
                ProPaywallCopy.outcomeMessageAr(outcome, store.state.value.isPro)
        } finally {
            _busy.value = false
        }
    }

    suspend fun restore() {
        if (_busy.value) return
        _busy.value = true
        try {
            store.restore()
            _products.value = gateway.queryProducts()
            _messageAr.value = ProPaywallCopy.restoreMessageAr(store.state.value.isPro)
        } finally {
            _busy.value = false
        }
    }
}

/** Opens the store's own subscription page. A device with nothing to handle the link is not a crash. */
private fun openStorePage(context: Context, url: String) {
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) { }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun ProPaywallScreen(
    gateway: BillingGateway,
    store: EntitlementStore,
    onBack: () -> Unit,
) {
    val p = LocalRafeeq.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val controller = remember(gateway, store) { ProPaywallController(gateway, store) }
    val entitlement by controller.entitlement.collectAsState()
    val availability by controller.availability.collectAsState()
    val products by controller.products.collectAsState()
    val busy by controller.busy.collectAsState()
    val messageAr by controller.messageAr.collectAsState()

    // Prices are read from Play when the screen opens, every time.
    LaunchedEffect(controller) { controller.load() }

    val state = PaywallModel.state(entitlement, availability, products)

    ScreenScaffold(title = "رفيق Pro", onBack = onBack) {
        // Designed band, old identity: Nile -> teal.
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(Brush.horizontalGradient(listOf(p.nile, p.brand)))
                .padding(RafeeqSpacing.md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                Text(
                    "رفيق Pro",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = RafeeqType.title,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                )
                Text(
                    "الاشتراك بيتم وبيتجدد من جوجل بلاي، وتقدر تلغيه في أي وقت من حسابك هناك.",
                    color = p.mint,
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                )
            }
        }

        when (state) {
            PaywallState.Loading -> LoadingState("بنجيب الأسعار من جوجل بلاي…")

            PaywallState.AlreadyPro -> RfCard {
                SectionTitle("Pro شغال على حسابك")
                Spacer(Modifier.height(RafeeqSpacing.sm))
                entitlement.sources.forEach { source ->
                    MutedText(ProPaywallCopy.sourceLabelAr(source), size = 13)
                }
                if (entitlement.sources.isEmpty()) {
                    MutedText("اشتراكك مفعّل.", size = 13)
                }
                // Changing a term is the store's own job, not a second purchase from here.
                Spacer(Modifier.height(RafeeqSpacing.sm))
                RfButtonSecondary(
                    text = "إدارة الاشتراك في جوجل بلاي",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { openStorePage(context, ProPaywallCopy.MANAGE_SUBSCRIPTION_URL) },
                )
            }

            // Play could not say what this account owns: no price, no buy button, and the three paths that can settle it.
            PaywallState.OwnershipUnavailable -> RfCard {
                SectionTitle("اشتراكك محتاج تأكيد")
                Spacer(Modifier.height(RafeeqSpacing.sm))
                MutedText(ProPaywallCopy.OWNERSHIP_UNKNOWN_AR, size = 13)
                Spacer(Modifier.height(RafeeqSpacing.sm))
                RfButton(
                    text = "جرّب تاني",
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { scope.launch { controller.load() } },
                )
                Spacer(Modifier.height(RafeeqSpacing.xs))
                RfButtonSecondary(
                    text = "استرجاع المشتريات",
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { scope.launch { controller.restore() } },
                )
                Spacer(Modifier.height(RafeeqSpacing.xs))
                RfButtonSecondary(
                    text = "إدارة الاشتراك في جوجل بلاي",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { openStorePage(context, ProPaywallCopy.MANAGE_SUBSCRIPTION_URL) },
                )
            }

            is PaywallState.Products -> {
                state.products.forEach { product ->
                    RfCard {
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    product.title.ifBlank { "رفيق Pro" },
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = RafeeqType.body,
                                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                    color = p.nile,
                                )
                                ProPaywallCopy.periodLabelAr(product.billingPeriodIso)?.let { period ->
                                    MutedText(period)
                                }
                            }
                            // Play's own formatted price, as returned.
                            Text(
                                product.formattedPrice,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = RafeeqType.title,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                                color = p.brand,
                            )
                        }
                        Spacer(Modifier.height(RafeeqSpacing.sm))
                        RfButton(
                            text = "اشترك",
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val activity = context.findActivity()
                                if (activity != null) {
                                    scope.launch {
                                        controller.buy(product) { chosen ->
                                            gateway.launchPurchase(activity, chosen)
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }

            is PaywallState.Unavailable -> RfCard {
                SectionTitle("الاشتراك مش متاح دلوقتي")
                Spacer(Modifier.height(RafeeqSpacing.sm))
                MutedText(state.reasonAr, size = 13)
                Spacer(Modifier.height(RafeeqSpacing.sm))
                RfButtonSecondary(
                    text = "جرّب تاني",
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { scope.launch { controller.load() } },
                )
            }
        }

        messageAr?.let { msg ->
            MutedText(msg, size = 13)
        }

        // Restore is always available: a reinstall or a second device
        // must find the subscription again without buying twice.
        if (state !is PaywallState.Loading) {
            RfButtonSecondary(
                text = "استرجاع المشتريات",
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = { scope.launch { controller.restore() } },
            )
        }
    }
}
