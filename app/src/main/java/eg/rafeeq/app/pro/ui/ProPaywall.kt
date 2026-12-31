package eg.rafeeq.app.pro.ui

import eg.rafeeq.app.i18n.ProTravelChrome

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import eg.rafeeq.app.pro.billing.BillingGateway
import eg.rafeeq.app.pro.billing.BillingProduct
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
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.onCardText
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
        "P1W" -> ProTravelChrome.tr("أسبوعي")
        "P1M" -> ProTravelChrome.tr("شهري")
        "P3M" -> ProTravelChrome.tr("كل 3 شهور (مصر فقط)")
        "P6M" -> ProTravelChrome.tr("كل 6 شهور")
        "P1Y" -> ProTravelChrome.tr("سنوي")
        else -> null
    }

    fun sourceLabelAr(source: GrantSource): String = when (source) {
        GrantSource.PLAY_PURCHASE -> ProTravelChrome.tr("اشتراكك شغال من جوجل بلاي.")
        GrantSource.SERVER_SUBSCRIPTION -> ProTravelChrome.tr("اشتراكك مفعّل على حسابك.")
        GrantSource.MANUAL_GRANT -> ProTravelChrome.tr("Pro مفعّل على حسابك من الإدارة.")
    }

    /** What to tell the user after a purchase attempt. Cancel is silent (null). */
    fun outcomeMessageAr(outcome: PurchaseOutcome, nowPro: Boolean): String? = when (outcome) {
        is PurchaseOutcome.Success ->
            if (nowPro) ProTravelChrome.tr("تمام، Pro بقى شغال على حسابك.")
            else ProTravelChrome.tr("الشراء تم، ولسه بنأكد التفعيل — دوس «استرجاع المشتريات» لو ما ظهرش.")
        // Money not landed yet: say activation is still being confirmed,
        // never that Pro is on.
        PurchaseOutcome.Pending ->
            ProTravelChrome.tr("الشراء تم، ولسه بنأكد التفعيل — دوس «استرجاع المشتريات» لو ما ظهرش.")
        PurchaseOutcome.UserCancelled -> null
        is PurchaseOutcome.Failed ->
            ProTravelChrome.tr("الشراء ما كملش. اتأكد من وسيلة الدفع في جوجل بلاي وجرّب تاني.")
    }

    fun restoreMessageAr(nowPro: Boolean): String =
        if (nowPro) ProTravelChrome.tr("لقينا اشتراكك، Pro شغال.")
        else ProTravelChrome.tr("ما لقيناش اشتراك شغال على حساب جوجل بلاي ده.")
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
        if (_busy.value) return
        _busy.value = true
        try {
            gateway.connect()
            _products.value = gateway.queryProducts()
            store.refresh()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _messageAr.value = ProTravelChrome.tr("تعذر الوصول لجوجل بلاي دلوقتي. جرّب تاني.")
        } finally {
            _busy.value = false
        }
    }

    suspend fun buy(
        productId: String,
        signedIn: () -> Boolean = { true },
        launch: suspend (String) -> PurchaseOutcome,
    ) {
        if (_busy.value) return
        // Refused before Play's sheet opens (review, 22 Dec): a signed-out buyer was charged and then told to sign
        // in, with nothing on the server to record the purchase against.
        if (!signedIn()) {
            _messageAr.value = eg.rafeeq.app.pro.billing.ProBuyGate.SIGNED_OUT_MESSAGE_AR
            return
        }
        _busy.value = true
        try {
            val outcome = launch(productId)
            // Success, pending, or already-owned (7): re-read entitlement. A
            // refresh failure after money moved must not turn the message into
            // "purchase failed" — the outcome message below says what happened.
            if (outcome is PurchaseOutcome.Success || outcome is PurchaseOutcome.Pending ||
                (outcome is PurchaseOutcome.Failed && outcome.responseCode == 7)
            ) {
                try { store.refresh() }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { /* message below still reports the purchase */ }
            }
            _messageAr.value =
                ProPaywallCopy.outcomeMessageAr(outcome, store.state.value.isPro)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _messageAr.value = ProTravelChrome.tr("الشراء ما كملش. جرّب تاني.")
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
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            _messageAr.value = ProTravelChrome.tr("تعذر استرجاع المشتريات دلوقتي. جرّب تاني.")
        } finally {
            _busy.value = false
        }
    }
}

@Composable
fun ProPaywallScreen(
    gateway: BillingGateway,
    store: EntitlementStore,
    onBack: () -> Unit,
    /** Whether a Play purchase can be bound to an account right now; checked before the sheet, never after. */
    signedIn: () -> Boolean = { true },
    /**
     * The account Play should bind this purchase to, sent as `obfuscatedExternalAccountId` (main, 23 Dec). The server's
     * `mayClaimPlayToken` compares it with the raw uid (`!accountId || String(accountId) === String(uid)`), so the
     * value is the uid itself, never a hash. This screen used to launch with no id at all, so a purchase made here
     * could not be tied to the buyer and the server's check passed on absence alone.
     */
    accountId: () -> String? = { null },
) {
    val p = LocalRafeeq.current
    val context = LocalContext.current
    // Same rule as the wall: LocalContext is a configuration context, so the Activity has to come from the host.
    val host = eg.rafeeq.app.ui.theme.LocalHostActivity.current
    val scope = rememberCoroutineScope()
    val controller = remember(gateway, store) { ProPaywallController(gateway, store) }
    val entitlement by controller.entitlement.collectAsState()
    val availability by controller.availability.collectAsState()
    val products by controller.products.collectAsState()
    val busy by controller.busy.collectAsState()
    val messageAr by controller.messageAr.collectAsState()

    // The tab bar goes away while the checkout is open, the same way the mushaf reader hides it.
    DisposableEffect(Unit) {
        ProCheckoutVisibility.open = true
        onDispose { ProCheckoutVisibility.open = false }
    }

    // Prices are read from Play when the screen opens, every time.
    LaunchedEffect(controller) { controller.load() }

    val state = PaywallModel.state(entitlement, availability, products)

    ScreenScaffold(title = ProTravelChrome.tr("رفيق Pro"), onBack = onBack, bottomClearance = false, largeTitle = false) {
        // Designed band, old identity: teal -> Nile, physical left to
        // right, so the dark Nile end sits at the Arabic start (right)
        // and the visible teal end at the left edge. The old order put
        // Nile at the left, where it melts into the night background
        // and the card read as faded/clipped on that side (screenshots
        // 85-90). The 1dp brand border defines the edge in both themes;
        // the colour pair is unchanged, so the paper-text contrast
        // measured below still holds at both ends.
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(FusionTokens.panelRadius))
                .background(Brush.horizontalGradient(listOf(p.brand, p.nile)))
                .border(1.dp, p.brand.copy(alpha = 0.55f), RoundedCornerShape(FusionTokens.panelRadius))
                .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                Text(
                    ProTravelChrome.tr("الاشتراك بيتم وبيتجدد من جوجل بلاي، وتقدر تلغيه في أي وقت من حسابك هناك."),
                    // paper, not mint: mint on the gradient's brand end
                    // measures 4.01:1 (classic) for this 12sp line, under
                    // 4.5:1; paper is 5.08:1 there and higher on the nile end.
                    color = p.paper,
                    fontSize = RafeeqType.caption,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                )
            }
        }

        when (state) {
            PaywallState.Loading -> LoadingState(ProTravelChrome.tr("بنجيب الأسعار من جوجل بلاي…"))

            PaywallState.AlreadyPro -> eg.rafeeq.app.ui.kit.RfCard {
                SectionTitle(ProTravelChrome.tr("Pro شغال على حسابك"))
                entitlement.sources.forEach { source ->
                    MutedText(ProPaywallCopy.sourceLabelAr(source), size = 13)
                }
            }

            is PaywallState.Products -> {
                state.products.forEach { product ->
                    eg.rafeeq.app.ui.kit.RfCard {
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    product.title.ifBlank { ProTravelChrome.tr("رفيق Pro") },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = RafeeqType.body,
                                    lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                                    color = p.onCardText,
                                )
                                ProPaywallCopy.periodLabelAr(product.billingPeriodIso)?.let { period ->
                                    MutedText(period)
                                }
                            }
                            // Play's own formatted price, as returned.
                            Text(
                                product.formattedPrice,
                                modifier = Modifier.padding(start = RafeeqSpacing.sm),
                                fontWeight = FontWeight.Bold,
                                fontSize = RafeeqType.title,
                                lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                                color = p.brandText,
                            )
                        }
                        RfButton(
                            text = ProTravelChrome.tr("اشترك"),
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight),
                            onClick = {
                                val activity = resolveHostActivity(host, context)
                                if (activity == null) {
                                    scope.launch { controller.load() } // never a silent dead button
                                } else {
                                    scope.launch {
                                        controller.buy(product.productId, signedIn) { id ->
                                            gateway.launchPurchase(activity, id, accountId())
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }

            is PaywallState.Unavailable -> eg.rafeeq.app.ui.kit.RfCard {
                // Muse's copy (17 Dec), verbatim: the store path says what to check and where
                // restore lives, instead of a dead end. Two buttons only - retry and restore.
                SectionTitle(ProTravelChrome.tr("مش قادرين نوصل لجوجل بلاي دلوقتي"))
                MutedText(
                    // One literal, not three: the dictionary is keyed by the whole sentence, and a lookup on the
                    // fragments found nothing.
                    ProTravelChrome.tr("الاشتراك في النسخة دي بيتم من جوجل بلاي. اتأكد إن النت شغال وإن حساب جوجل مسجل على الجهاز، وبعدين جرّب تاني. لو اشتركت قبل كده، استرجع مشترياتك من الزرار اللي تحت."),
                    size = 13
                )
                RfButtonSecondary(
                    text = ProTravelChrome.tr("جرّب تاني"),
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight),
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
                text = ProTravelChrome.tr("استرجاع المشتريات"),
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight),
                onClick = { scope.launch { controller.restore() } },
            )
        }
        // Full width (scaffold 16dp both sides), no side lane: the one
        // FAB clearance is this spacer inside the scroll (84dp + the
        // scaffold column's 12dp gap = the unified 96dp total), with the
        // scaffold's own bottom clearance off so they never stack.
        Spacer(Modifier.height(84.dp))
    }
}
