package eg.rafeeq.app.pro.ui

import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.i18n.ProTravelChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.pro.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.subtleText
import eg.rafeeq.app.ui.fusion.FusionTokens
import kotlinx.coroutines.launch
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * Port of components/SubscriptionCard.jsx for the Play build only (IS_PLAY_BUILD, HEALTH_FEATURES off): the legacy hides every manual
 * InstaPay/PayPal piece there, so none is built. Not ported: the payment-requests list and reply form (manual flow only).
 * Colours and type come from the official palette/type tokens only.
 * Firestore subscription state comes in through [status]; the live Play Billing and promo API come through the seams.
 */
/**
 * «3 أيام», not «3 يوم»: Arabic counts its days differently at one, two, three to ten, and eleven and up, and the
 * card was printing the singular after every number. A countdown that reads wrong is the kind of line a person
 * stops trusting the rest of the screen over.
 */
private fun daysLeftAr(days: Int): String = when {
    days <= 0 -> ProTravelChrome.tr("0 يوم")
    days == 1 -> ProTravelChrome.tr("يوم واحد")
    days == 2 -> ProTravelChrome.tr("يومين")
    days in 3..10 -> ProTravelChrome.tr("{days} أيام", mapOf("days" to days))
    else -> ProTravelChrome.tr("{days} يومًا", mapOf("days" to days))
}

@Composable
fun SubscriptionCard(
    status: SubscriptionStatus?, loading: Boolean, viaFamily: Boolean,
    modifier: Modifier = Modifier, policy: ProPolicy = ProPolicy(), startExpanded: Boolean = false, renewalGraceExpiresMs: Long? = null,
    onAndroid: Boolean = true, billing: PlayBilling = NoPlayBilling, promo: PromoRedeemer = NoPromoRedeemer,
    onOpenPlayStore: () -> Unit = {}, initialMsg: Pair<String, String> = "" to "", initialPlayMsg: String = "", initialPlans: List<PlayPlan> = emptyList(),
    /** True when the caller supplies the manual InstaPay/PayPal route, which is the only way to Pro in the APK build. */
    manualAvailable: Boolean = false, manualPro: @Composable () -> Unit = {},
) {
    // The card itself enforces the channel, not only its callers: a manual route handed to the Play build
    // is never rendered there.
    val manualAvailable = manualAvailable && !eg.rafeeq.app.BuildConfig.PLAY_BUILD
    val playEnabled = eg.rafeeq.app.BuildConfig.PLAY_BUILD && billing.available
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(startExpanded) }
    // The Pro banner above sets this seam after the card exists, so follow a later true (never force it shut).
    LaunchedEffect(startExpanded) { if (startExpanded) expanded = true }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf(initialMsg) }
    var playBusy by remember { mutableStateOf(false) }
    var playMsg by remember { mutableStateOf(initialPlayMsg) }
    var plans by remember { mutableStateOf(initialPlans) }
    val isPro = status?.isPro == true
    val grace = status?.inRenewalGrace == true
    val showPayment = !loading && ProCopy.shouldShowPayment(isPro, grace)
    var retry by remember { mutableStateOf(0) }
    // Synchronous guards: busy state alone lets a same-frame double tap launch
    // two purchases / two promo redemptions before recomposition disables it.
    val playGuard = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val promoGuard = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var loadingPlans by remember { mutableStateOf(false) }
    LaunchedEffect(expanded, showPayment, onAndroid, playEnabled, retry) {
        if (expanded && showPayment && onAndroid && playEnabled) {
            loadingPlans = true
            try {
                plans = kotlinx.coroutines.withTimeoutOrNull(15000L) { billing.loadPlans() }.orEmpty()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                plans = emptyList()
            } finally {
                loadingPlans = false
            }
        }
    }
    val ink = if (dark) p.paper else p.nile
    val muted = p.muted
    val slate = p.subtleText // role, not raw subtle: raw is 4.37–4.44:1 on light paper in 11 themes
    val paper = if (dark) p.night else p.paper
    val lineC = p.divider.copy(alpha = 0.7f)
    val shape = RoundedCornerShape(FusionTokens.panelRadius)
    // Brand -> Nile, physical left to right, never brandLight: paper
    // text on the brandLight end measured 1.37:1, and both ends of
    // this gradient carry the light label. Direction matches the
    // paywall band: dark Nile at the Arabic start (right), visible
    // teal at the left edge, where Nile melted into the night
    // background and the button read as faded/clipped (85-90). The
    // gradient buttons below also take a 1dp brand border so the
    // edge stays defined in both themes.
    val grad = Brush.horizontalGradient(listOf(p.brand, p.nile))
    Surface(modifier.fillMaxWidth(), shape = shape, color = eg.rafeeq.app.ui.theme.rafeeqCard(), border = BorderStroke(1.dp, lineC), shadowElevation = 1.dp) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = FusionTokens.rowMinHeight).clickable2 { expanded = !expanded }.padding(horizontal = FusionTokens.pageMargin, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(if (isPro) p.brass.copy(alpha = 0.18f) else p.brand.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.rf_account_badge_check), null, Modifier.size(16.dp), tint = if (isPro) p.goldDeep else p.brand)
                    }
                    Column(Modifier.weight(1f)) {
                        when {
                            loading -> Text(ProTravelChrome.tr("جارٍ التحقق من الباقة..."), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = muted)
                            isPro -> Text(buildString {
                                append(status?.packageName?.ifEmpty { ProTravelChrome.tr("رفيق Pro") } ?: ProTravelChrome.tr("رفيق Pro")); append(" ✓")
                                // The expiry is only stated when it is known: «حتى» with nothing after it is a
                                // claim about a date nobody read.
                                status?.expiresAt?.let { append(" ·\u00A0" + ProTravelChrome.tr("حتى") + "\u00A0\u2066"); append(SubscriptionLogic.fmtDate(it)); append("\u2069") }
                            }, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = ink)
                            else -> Text(if (status?.tier == "expired") ProTravelChrome.tr("انتهت باقة Pro") else ProTravelChrome.tr("الباقة الأساسية"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(50), color = paper) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!loading) Text(if (isPro) ProTravelChrome.tr("التفاصيل والتجديد") else ProTravelChrome.tr("الباقات"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.nile)
                        Icon(painterResource(if (expanded) R.drawable.rf_chevron_up else R.drawable.rf_chevron_down), null, Modifier.size(12.dp), tint = if (dark) p.mint else p.nile)
                    }
                }
            }
            if (expanded) {
                HorizontalDivider(color = lineC)
                Column(Modifier.padding(FusionTokens.pageMargin), verticalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
                    // R48: a Pro user is shown the status and the dates, never the benefits list or the plan
                    // comparison. Those exist to sell a subscription he already has.
                    if (!isPro) Surface(shape = RoundedCornerShape(FusionTokens.ticketRadius), color = paper) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(ProTravelChrome.tr("مزايا رفيق Pro:"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = ink)
                            ProCopy.benefits(policy.proDocuments, false).forEach { Text("• $it", fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = slate) }
                            if (viaFamily) Text(ProTravelChrome.tr("• Pro مفتوح لك من اشتراك الأسرة اللي انت عضو فيه، فمش محتاج تدفع ولا تشترك لوحدك."), Modifier.padding(top = 4.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.brandText)
                        }
                    }
                    if (!isPro) {
                    // A real table: the web lets the browser size the three columns to their content (components/
                    // SubscriptionCard.jsx:404-405, a plain <table class="w-full text-xs">), and Compose has no such
                    // auto layout, so the columns are fixed weights and every cell centres in its own column. Centring
                    // is what makes the Free/Pro header sit over the middle of the column it names instead of at its
                    // right edge, where a short header reads as belonging to the label beside it. The label column is
                    // the widest content and is allowed to wrap; the two value columns carry the comparison, so they
                    // get the room (1.15 / 1 / 1) and 6dp of side padding. The longest value, «ذهبي، زمردي، ليلي», still takes
                    // two lines at 320dp and at 393dp: it needs about 150px of text and the column has 110.
                    Column(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth()) {
                            Text("", Modifier.weight(1.15f))
                            Text(ProTravelChrome.tr("المجاني"), Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 8.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, textAlign = TextAlign.Center)
                            Text("Pro", Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 8.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText, textAlign = TextAlign.Center)
                        }
                        ProCopy.comparisonRows(policy, false).forEach { r ->
                            HorizontalDivider(color = lineC)
                            Row(Modifier.fillMaxWidth()) {
                                Text(ProTravelChrome.tr(r.label), Modifier.weight(1.15f).padding(horizontal = 6.dp, vertical = 8.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                                Text(ProTravelChrome.tr(r.free), Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 8.dp), fontSize = RafeeqType.caption, color = ink, textAlign = TextAlign.Center)
                                Text(ProTravelChrome.tr(r.pro), Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 8.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    Text(ProCopy.dataNote(policy, false), fontSize = RafeeqType.caption, color = ink)
                    }
                    if (grace) Surface(shape = RoundedCornerShape(RafeeqRadius.small), color = paper) { Text(ProTravelChrome.tr("مهلة التجديد المؤقتة بتنتهي {date}", mapOf("date" to eg.rafeeq.app.assistant.DmyTime.format(renewalGraceExpiresMs))), Modifier.fillMaxWidth().padding(8.dp), fontSize = RafeeqType.caption, color = ink) }
                    if (isPro) {
                        Surface(shape = RoundedCornerShape(FusionTokens.ticketRadius), color = paper, border = BorderStroke(1.dp, lineC)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                status?.startsAt?.takeIf { it.isNotEmpty() }?.let { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(ProTravelChrome.tr("تاريخ البداية"), Modifier.weight(1f), fontSize = RafeeqType.caption, color = muted); Text("\u2066${SubscriptionLogic.fmtDate(it)}\u2069", Modifier.padding(start = 8.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink) } }
                                // A date and a countdown are only stated when they are known. A Pro user whose
                                // record this screen does not hold gets the tier, not "—" and not ProTravelChrome.tr("0 يوم").
                                status?.expiresAt?.let { exp ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(ProTravelChrome.tr("تاريخ الانتهاء"), Modifier.weight(1f), fontSize = RafeeqType.caption, color = muted); Text("\u2066${SubscriptionLogic.fmtDate(exp)}\u2069", Modifier.padding(start = 8.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink) }
                                }
                                if ((status?.daysRemaining ?: 0) > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(ProTravelChrome.tr("المدة المتبقية"), fontSize = RafeeqType.caption, color = muted)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Icon(painterResource(R.drawable.rf_clock), null, Modifier.size(12.dp), tint = p.brandText); Text(daysLeftAr(status?.daysRemaining ?: 0), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText) }
                                }
                                if (status?.isExpiringSoon == true) Surface(Modifier.padding(top = 8.dp), shape = RoundedCornerShape(FusionTokens.actionRadius), color = p.brass.copy(alpha = 0.15f)) {
                                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(painterResource(R.drawable.rf_alert_triangle), null, Modifier.size(16.dp), tint = p.goldDeep)
                                        Text(ProTravelChrome.tr("اشتراكك قرب ينتهي. باقي {days}. جدّد أو مدّد من الباقات اللي تحت.", mapOf("days" to daysLeftAr(status?.daysRemaining ?: 0))), Modifier.weight(1f), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.goldDeep)
                                    }
                                }
                            }
                        }
                    }
                    if (showPayment) {
                        Surface(shape = RoundedCornerShape(FusionTokens.ticketRadius), color = paper, border = BorderStroke(1.dp, lineC)) {
                            // Card on its content + 16 (lane A, 22 Dec), not 12 with dead air around it.
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                // One title formulation for the manual route: the block below
                                // carries «الاشتراك اليدوي في رفيق Pro» at 17/600, so this card
                                // prints no competing «اشترك في رفيق Pro» / «جدّد أو مدّد
                                // اشتراكك» above it. Play and closed states keep their own line.
                                if (!manualAvailable) Text(
                                    if (playEnabled) { if (isPro) ProTravelChrome.tr("جدّد أو مدّد رفيق Pro عبر جوجل بلاي") else ProTravelChrome.tr("اشترك في رفيق Pro عبر جوجل بلاي") }
                                    else ProTravelChrome.tr("الاشتراك مش مفتوح لسه"),
                                    fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.SemiBold, color = ink
                                )
                                if (!playEnabled) {
                                    if (manualAvailable) {
                                        // The APK build has no billing client and is not meant to have one: the owner
                                        // takes InstaPay or PayPal and activates the account himself, so the manual
                                        // route replaces the "not open" line rather than sitting beside it.
                                        manualPro()
                                    } else {
                                        // No billing implementation exists yet: no buy row, no store link, and no claim
                                        // that a purchase can be made here. Pro features stay locked, which is the truth.
                                        Text(
                                            ProTravelChrome.tr("مفيش اشتراك متاح للشرا دلوقتي، ومش هيتخصم منك أي مبلغ. أول ما يفتح هتلاقي الباقات هنا."),
                                            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = muted
                                        )
                                    }
                                }
                                if (onAndroid && playEnabled) {
                                    if (plans.isEmpty() && !loadingPlans) {
                                        RfTextAction(ProTravelChrome.tr("الباقات مش متاحة دلوقتي. حاول تاني"), onClick = { retry++ })
                                    } else if (plans.isEmpty()) Text(ProTravelChrome.tr("جارٍ تحميل الباقات من جوجل بلاي..."), fontSize = RafeeqType.caption, color = muted)
                                    plans.chunked(2).forEach { planRow ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        planRow.forEach { plan ->
                                            Box(Modifier.weight(1f).heightIn(min = FusionTokens.actionHeight).clip(RoundedCornerShape(FusionTokens.actionRadius)).background(grad).border(1.dp, p.brand.copy(alpha = 0.55f), RoundedCornerShape(FusionTokens.actionRadius)).clickable2(!playBusy) {
                                                if (!playGuard.compareAndSet(false, true)) return@clickable2
                                                playBusy = true; playMsg = ""
                                                scope.launch {
                                                    try {
                                                        playMsg = try { SubscriptionLogic.playBoughtMessage(billing.buy(plan)) }
                                                            catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                                            catch (e: Exception) { e.message?.takeIf { it.isNotEmpty() } ?: SubscriptionLogic.PLAY_BUY_FAILED }
                                                    } finally { playBusy = false; playGuard.set(false) }
                                                }
                                            }.padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                                                Text("${SubscriptionLogic.planLabel(plan.id)} · \u2066${plan.priceString}\u2069", fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = p.paper)
                                            }
                                        }
                                        if (planRow.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                    }
                                    Box(Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight).clip(RoundedCornerShape(FusionTokens.actionRadius)).background(eg.rafeeq.app.ui.theme.rafeeqCard()).clickable2(!playBusy) {
                                        if (!playGuard.compareAndSet(false, true)) return@clickable2
                                        playBusy = true; playMsg = ""
                                        scope.launch {
                                            try {
                                                playMsg = try { billing.restore()?.let { SubscriptionLogic.playRestoredMessage(it) } ?: SubscriptionLogic.PLAY_RESTORE_NONE }
                                                    catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                                    catch (e: Exception) { e.message?.takeIf { it.isNotEmpty() } ?: SubscriptionLogic.PLAY_RESTORE_FAILED }
                                            } finally { playBusy = false; playGuard.set(false) }
                                        }
                                    }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) { Text(ProTravelChrome.tr("استرجاع اشتراكي"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = slate) }
                                    Text(ProTravelChrome.tr("الدفع والتجديد والإلغاء بيتم من جوجل بلاي. تقدر تلغي في أي وقت من اشتراكاتك في Google Play."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = muted)
                                } else if (playEnabled) {
                                    Row(Modifier.heightIn(min = FusionTokens.minTarget).clip(RoundedCornerShape(FusionTokens.actionRadius)).background(p.brand).clickable2 { onOpenPlayStore() }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(painterResource(R.drawable.rf_external_link), null, Modifier.size(12.dp), tint = p.paper)
                                        Text(ProTravelChrome.tr("الاشتراك من تطبيق رفيق على جوجل بلاي"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.paper)
                                    }
                                }
                                if (playMsg.isNotEmpty()) Text(playMsg, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = p.brandText)
                            }
                        }
                    }
                    if (showPayment && promo !== eg.rafeeq.app.pro.NoPromoRedeemer) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(ProTravelChrome.tr("تفعيل كود برومو"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            // The ticket icon sits in a start-padded row:
                            // a physical offset(x = 24.dp) pushed it out
                            // of the field on the RTL side. The field
                            // itself is a 48dp-minimum target.
                            Row(
                                Modifier.weight(1f).heightIn(min = FusionTokens.minTarget)
                                    .clip(RoundedCornerShape(FusionTokens.actionRadius)).background(paper)
                                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(painterResource(R.drawable.rf_transport_ticket), null, Modifier.size(16.dp), tint = p.muted)
                                Box(Modifier.weight(1f)) {
                                    if (code.isEmpty()) Text(ProTravelChrome.tr("مثال: RAFEEQ-PRO-30"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = muted, modifier = Modifier.fillMaxWidth(), style = TextStyle(textDirection = TextDirection.Ltr), textAlign = TextAlign.Start)
                                    BasicTextField(code, { code = it.uppercase() }, Modifier.fillMaxWidth(), singleLine = true,
                                        textStyle = TextStyle(fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink, textDirection = TextDirection.Ltr))
                                }
                            }
                            val can = SubscriptionLogic.canRedeem(code, busy)
                            Box(Modifier.heightIn(min = FusionTokens.actionHeight).clip(RoundedCornerShape(FusionTokens.actionRadius)).background(grad).border(1.dp, p.brand.copy(alpha = 0.55f), RoundedCornerShape(FusionTokens.actionRadius)).clickable2(can) {
                                if (!promoGuard.compareAndSet(false, true)) return@clickable2
                                busy = true; msg = "" to ""
                                scope.launch {
                                    try {
                                        try { val r = promo.redeem(code); code = ""; msg = "ok" to SubscriptionLogic.redeemedMessage(r) }
                                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                                        catch (e: Exception) { msg = "err" to (e.message?.takeIf { it.isNotEmpty() } ?: SubscriptionLogic.REDEEM_FAILED) }
                                    } finally { busy = false; promoGuard.set(false) }
                                }
                            }.padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                                Text(if (busy) ProTravelChrome.tr("جارٍ التفعيل...") else ProTravelChrome.tr("تفعيل"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.paper.copy(alpha = if (can || busy) 1f else 0.5f))
                            }
                        }
                        if (msg.second.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (msg.first == "ok") Icon(painterResource(R.drawable.rf_check_circle_2), null, Modifier.size(16.dp), tint = p.brandText)
                            Text(msg.second, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = if (msg.first == "ok") p.brand else p.danger)
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.clickable2(enabled: Boolean = true, onClick: () -> Unit): Modifier = this.clickable(enabled = enabled, onClick = onClick)
