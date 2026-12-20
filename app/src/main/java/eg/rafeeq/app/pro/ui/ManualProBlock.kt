package eg.rafeeq.app.pro.ui

import eg.rafeeq.app.i18n.ProTravelChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import eg.rafeeq.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.pro.ManualPayRoute
import eg.rafeeq.app.pro.ManualPaymentRules
import eg.rafeeq.app.pro.ManualPlan
import eg.rafeeq.app.pro.ManualPro
import eg.rafeeq.app.pro.ManualProConfig
import eg.rafeeq.app.pro.ScreenshotPick
import eg.rafeeq.app.pro.rememberPaymentScreenshotPicker
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.selectedBorder
import kotlinx.coroutines.launch

/*
 * The manual Pro flow, on the account screen where the subscription card already lives: the three plans, the two
 * payment routes the dashboard owns, and the transfer screenshot. Same shapes and sizes as the card around it (12sp
 * floor, 12dp inner padding, paper surfaces, one brand gradient for the single primary action).
 *
 * The block never decides that anyone is Pro. It collects a request; the owner activates the account from the
 * dashboard and the app reads that back through Entitlements.
 */

@Composable private fun mpInk() = if (LocalIsDark.current) Color(0xFFE5E7EB) else LocalRafeeq.current.ink
@Composable private fun mpMuted() = if (LocalIsDark.current) Color(0xFFC4D6D2) else Color(0xFF40565B)
@Composable private fun mpPaper() = if (LocalIsDark.current) LocalRafeeq.current.night2 else Color.White
@Composable private fun mpLine() = if (LocalIsDark.current) LocalRafeeq.current.nightLine else LocalRafeeq.current.line

@Composable
fun ManualProBlock(
    config: ManualProConfig?,
    busy: Boolean,
    result: String,
    sent: Boolean,
    onOpen: (String) -> Unit,
    onSubmit: (ManualPlan, ManualPayRoute, ScreenshotPick.Ok) -> Unit,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
) {
    // Defence in depth: callers already gate this, but the manual route must be absent from the Play build
    // even if a future caller forgets - Google refuses a digital sale outside Play billing.
    if (eg.rafeeq.app.BuildConfig.PLAY_BUILD) return
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val picker = rememberPaymentScreenshotPicker()
    val scope = rememberCoroutineScope()
    var planId by remember(config) { mutableStateOf("") }
    var methodId by remember(config) { mutableStateOf("") }
    var shot by remember { mutableStateOf<ScreenshotPick.Ok?>(null) }
    // A receipt is proof of ONE transfer, to ONE address, for ONE amount. Carrying it across a method or plan change
    // sent an InstaPay receipt with a PayPal request (main, 21 Dec), so a change clears it and asks for the right one.
    androidx.compose.runtime.LaunchedEffect(methodId, planId) {
        if (shot != null) { shot = null; shotMsg = ProTravelChrome.tr("اخترت وسيلة أو باقة تانية — ارفع صورة التحويل بتاعتها.") }
    }
    var shotMsg by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }

    val plans = config?.plans.orEmpty()
    val routes = config?.routes.orEmpty()
    // A plan and a route start selected (both stay one tap from changing),
    // so the screenshot is the only gate left: pick the image and the send
    // button opens. Without this the button stayed grey after the image
    // for a choice the screen never said was still missing.
    LaunchedEffect(plans, routes) {
        if (planId.isEmpty()) plans.firstOrNull()?.let { planId = it.id }
        if (methodId.isEmpty()) routes.firstOrNull()?.let { methodId = it.id }
    }
    val plan = plans.firstOrNull { it.id == planId }
    val route = routes.firstOrNull { it.id == methodId }
    val ready = plan != null && route != null && shot != null && !busy && !sent

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showTitle) Text(ProTravelChrome.tr(ManualPro.TITLE), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = mpInk())
        Text(ProTravelChrome.tr(ManualPro.HOW), fontSize = 12.sp, lineHeight = 20.sp, color = mpMuted())
        if (config != null && config.note.isNotBlank()) {
            Text(ProTravelChrome.tr(config.note), fontSize = 12.sp, lineHeight = 20.sp, color = mpMuted())
        }

        if (sent) {
            Surface(
                shape = RoundedCornerShape(12.dp), color = p.brand.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, p.brand.copy(alpha = 0.40f))
            ) {
                Text(
                    ProTravelChrome.tr(ManualPro.PENDING), Modifier.fillMaxWidth().padding(12.dp),
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = mpInk()
                )
            }
        } else {
            if (config == null) {
                // Still loading: «الدفع مش متاح» here was a false alarm on every open.
                Text(ProTravelChrome.tr("جاري تحميل الباقات..."), fontSize = 12.sp, lineHeight = 20.sp, color = mpMuted())
            } else if (routes.isEmpty()) {
                // No links from the dashboard yet: say that, and show no button that goes nowhere.
                Text(ProTravelChrome.tr(ManualPro.ROUTES_MISSING), fontSize = 12.sp, lineHeight = 20.sp, color = p.warning)
            } else {
                Text(ProTravelChrome.tr("1 · ادفع بالطريقة اللي تناسبك"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = mpInk())
                routes.forEach { r ->
                    val selected = r.id == methodId
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) p.brand.copy(alpha = if (dark) 0.18f else 0.08f) else mpPaper(),
                        border = BorderStroke(1.dp, if (selected) p.selectedBorder else mpLine()),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth()
                                .selectable(selected = selected, enabled = !busy, role = Role.RadioButton) { methodId = r.id }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioMark(selected)
                            Spacer(Modifier.width(10.dp))
                            // Both routes sit on the same white plate. The plate carries the card
                            // line as its border: on the light theme a borderless white plate on a
                            // white card is invisible, so PayPal (a transparent vector) looked
                            // plateless and smaller than InstaPay (a white-backed PNG) in the
                            // light screenshot. Same 42dp box, same 6dp inset, both themes.
                            // PayPal is matched by its full name only: contains("باي") also matches
                            // «إنستاباي» and put the PayPal mark on the InstaPay row.
                            val isPaypal = r.id.contains("paypal", true) || r.label.contains("PayPal", true) || r.label.contains("باي بال")
                            Surface(
                                shape = RoundedCornerShape(10.dp), color = Color.White,
                                border = BorderStroke(1.dp, mpLine()),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Image(
                                    painterResource(if (isPaypal) R.drawable.paypal_logo else R.drawable.instapay_logo),
                                    contentDescription = r.label,
                                    modifier = Modifier.fillMaxSize().padding(6.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(ProTravelChrome.tr(r.label), fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = mpInk())
                                Text(if (selected) ProTravelChrome.tr("مختارة") else ProTravelChrome.tr("اضغط للاختيار"), fontSize = 12.sp, color = mpMuted())
                            }
                            // Opening the link is separate from choosing the method: a person can look at the
                            // address before they pay, and choosing the row is what the request records.
                            // brandText for the same reason as the price: this link sits on the
                            // selected wash, where brand alone is under 4.5:1 in every dark theme.
                            // The link belongs to the chosen route only:
                            // two identical links invited opening the
                            // wrong one; selecting a row reveals its link.
                            if (selected) {
                                // 48dp touch floor: at 6dp vertical padding
                                // this link was a ~30dp target nested in the
                                // selectable row, the easiest tap to miss in
                                // the whole flow.
                                Text(ProTravelChrome.tr("افتح الرابط ↗"), Modifier.heightIn(min = 48.dp).clickable { onOpen(r.url) }.padding(horizontal = 6.dp).wrapContentHeight(Alignment.CenterVertically), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.brandText)
                            }
                        }
                    }
                }
            }

            Text(ProTravelChrome.tr("2 · اختر الباقة"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = mpInk())
            // The plans. One tap selects, and the price is the plan's own number, never a computed one.
            plans.forEach { pl ->
                val selected = pl.id == planId
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) p.brand.copy(alpha = if (dark) 0.18f else 0.08f) else mpPaper(),
                    border = BorderStroke(1.dp, if (selected) p.selectedBorder else mpLine()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = selected, enabled = !busy, role = Role.RadioButton) { planId = pl.id }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioMark(selected)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(ProTravelChrome.tr(pl.label), fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = mpInk())
                                // Savings badge only when the arithmetic is
                                // true against the monthly plan, same
                                // currency — prices themselves never change.
                                // The saving is arithmetic on the currency the person is looking at: comparing
                                // dollar prices against a pound monthly plan showed 58% on the yearly plan instead
                                // of 28% (main, 21 Dec).
                                val paypalNow = methodId?.contains("paypal", true) == true
                                fun amountIn(p: eg.rafeeq.app.pro.ManualPlan): Double =
                                    if (paypalNow && p.amountUsd > 0) p.amountUsd else p.amount
                                val monthly = plans.firstOrNull { it.months == 1 && it.currency == pl.currency }
                                val saving = if (monthly != null && pl.months > 1 && amountIn(monthly) > 0) {
                                    ((amountIn(monthly) * pl.months - amountIn(pl)) / (amountIn(monthly) * pl.months) * 100).toInt()
                                } else 0
                                if (saving > 0) {
                                    Surface(shape = RoundedCornerShape(8.dp), color = p.brand.copy(alpha = if (dark) 0.28f else 0.14f)) {
                                        Text(
                                            ProTravelChrome.tr("أوفر {percent}٪", mapOf("percent" to saving)),
                                            Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText,
                                        )
                                    }
                                }
                            }
                            if (pl.months > 1) {
                                // Same currency as the price beside it: the per-month figure is an aside, and an
                                // aside in a different currency than the number it explains is worse than none.
                                val paypal = methodId?.contains("paypal", true) == true && pl.amountUsd > 0
                                val perMonth = if (paypal) pl.amountUsd / pl.months else pl.amount / pl.months
                                Text(
                                    if (paypal) ProTravelChrome.tr("يعادل \${amount} شهريًا", mapOf("amount" to String.format(java.util.Locale.US, "%.2f", perMonth)))
                                    else ProTravelChrome.tr("يعادل {amount} ج.م شهريًا", mapOf("amount" to String.format(java.util.Locale.US, "%.2f", perMonth))),
                                    fontSize = RafeeqType.caption, color = mpMuted(),
                                )
                            }
                        }
                        // brandText, not brand: brand on the selected wash measured 2.69:1 in the
                        // classic dark theme (2.28–2.92 across all 13). brandText is mint on dark
                        // (10.63–12.01:1 on that wash) and brand on light (4.76–6.70:1) — every
                        // theme clears 4.5:1 for this 13sp price.
                        // The price follows the route the person picked: EGP on InstaPay, dollars on PayPal
                        // (Ahmed, 21 Dec — the screen kept showing pounds after switching to PayPal).
                        Text(pl.priceTextFor(methodId), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selected) p.brandText else mpInk())
                    }
                }
            }

            // A label, not a third instruction (Muse, 2026-12-19, item 6: the
            // upload instruction appeared in three phrasings). The one instruction
            // is on the control itself; the error line repeats it only on failure.
            Text(ProTravelChrome.tr("3 · صورة التحويل"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = mpInk())
            // The screenshot. One image, the transfer itself.
            Surface(
                shape = RoundedCornerShape(12.dp), color = mpPaper(), border = BorderStroke(1.dp, mpLine()),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !busy && !picking) {
                        if (picking) return@clickable
                        picking = true
                        scope.launch {
                          try {
                            when (val picked = picker.pick()) {
                                is ScreenshotPick.Ok -> { shot = picked; shotMsg = "" }
                                // A cancelled or unreadable pick never throws away
                                // an image that was already ready to send.
                                ScreenshotPick.TooBig -> if (shot == null) shotMsg = ProTravelChrome.tr(ManualPro.TOO_BIG)
                                ScreenshotPick.Failed -> if (shot == null) shotMsg = ProTravelChrome.tr(ManualPro.PICK_FAILED)
                            }
                          } finally { picking = false }
                        }
                    }.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    // One instruction, on the control: «ارفع صورة التحويل». The tile
                    // carries an icon and a 64dp floor so its content fills it — a
                    // single 12sp line in a full-width row left ~70% of the button
                    // empty (Muse, 2026-12-19, item 6).
                    Icon(
                        painterResource(R.drawable.lucide_upload), contentDescription = null,
                        tint = if (shot == null) p.brandText else mpMuted(),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        shot?.let { ProTravelChrome.tr("الصورة جاهزة · {size}", mapOf("size" to ManualPaymentRules.bytesLabel(it.bytes))) } ?: ProTravelChrome.tr("ارفع صورة التحويل"),
                        Modifier.weight(1f).padding(end = 8.dp),
                        fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = if (shot == null) p.brandText else mpInk()
                    )
                    if (shot != null) {
                        Text(ProTravelChrome.tr("غيّر"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.brandText)
                    }
                }
            }
            if (shotMsg.isNotEmpty()) Text(shotMsg, fontSize = 12.sp, lineHeight = 20.sp, color = p.danger)

            // The request is reviewed by hand and nothing here activates anything. Said before the button rather than
            // after the tap, so nobody pays expecting the feature to unlock the moment they submit.
            Text(
                ProTravelChrome.tr("الطلب بيتبعت للمراجعة، وبنفعّل رفيق Pro على حسابك بعد ما نتأكد من التحويل. التفعيل مش فوري."),
                fontSize = 12.sp, lineHeight = 20.sp, color = mpMuted()
            )

            if (!busy && !ready) {
                // Why the button is not live, in the form's own words rather than a greyed button with no reason.
                val why = ManualPaymentRules.validate(plan, route, shot?.dataUrl.orEmpty())
                if (why != null && (plan != null || methodId.isNotEmpty() || shot != null)) {
                    Text(why, fontSize = 12.sp, color = mpMuted())
                }
            }

            Button(
                onClick = { val s = shot; if (ready && plan != null && route != null && s != null) onSubmit(plan, route, s) },
                enabled = ready,
                // Full content width, no permanent 64dp lane: the lane left the button at
                // ~80% width with a dead column beside it even when the floating R was far
                // below it (measured x=48–929 against cards at 48–1121 in the screenshot).
                // FAB clearance belongs to the scroll container's bottom padding — the
                // dedicated screen already ends with a 96dp spacer — not to this button.
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), // 48dp touch floor, like every other action
                shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
            ) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .background(
                            if (ready) Brush.linearGradient(listOf(p.nile, p.brand))
                            else Brush.linearGradient(listOf(mpLine(), mpLine())),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    // The Box paints its own background, so the shared button's disabled colours never reach
                    // here: white on the disabled mpLine() was 1.27:1, unreadable in sweep #28. The label
                    // follows the same state as the background — white on the gradient, muted on the line.
                    Text(if (busy) ProTravelChrome.tr("بنبعت الطلب...") else ProTravelChrome.tr("إرسال الطلب"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (ready) Color.White else mpMuted())
                }
            }
        }

        if (result.isNotEmpty()) Text(result, fontSize = 12.sp, lineHeight = 20.sp, color = p.danger)
    }
}

/**
 * The website build's answer to «الباقات»: the manual route, on its own screen.
 *
 * The Play build sells through Play billing and nothing else; this build has no store to sell through, so the same
 * entry opens this. It shows the plans at the price of record (settings/pricing), the InstaPay and PayPal links the
 * owner published, and the screenshot hand-off - the whole flow the account card already carried, without needing
 * the person to find the card and expand it.
 */
@Composable
fun ManualProScreen(request: ProRequest, onBack: () -> Unit) {
    if (eg.rafeeq.app.BuildConfig.PLAY_BUILD) return
    LaunchedEffect(Unit) { request.load() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            // Full width, 16dp both sides, no side lane; bottom is 0 here
            // because the spacer at the end of this scroll column is the
            // one FAB clearance (84dp + this column's 12dp gap = the
            // unified 96dp total; the old all-round padding stacked on it).
            .padding(start = eg.rafeeq.app.ui.theme.RafeeqSpacing.lg, end = eg.rafeeq.app.ui.theme.RafeeqSpacing.lg, top = eg.rafeeq.app.ui.theme.RafeeqSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(eg.rafeeq.app.ui.theme.RafeeqSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                ProTravelChrome.tr("رجوع"),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = LocalRafeeq.current.brandText,
                // 48dp touch floor: 10dp vertical padding around 13sp
                // text was a ~38dp target for the only way back.
                modifier = Modifier.heightIn(min = 48.dp).clickable { onBack() }.padding(horizontal = 8.dp).wrapContentHeight(Alignment.CenterVertically),
            )
            // No weighted spacer: it squeezed the title into half the row
            // and broke «Pro» onto its own line (sweep #26). The title
            // takes the rest of the row and stays on one line.
            Text(ProTravelChrome.tr(ManualPro.TITLE), Modifier.weight(1f), fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold, color = mpInk(), maxLines = 1)
        }
        // HOW is printed once, inside the block below — not again here.
        ManualProBlock(
            config = request.config,
            busy = request.busy,
            result = request.result,
            sent = request.sent,
            onOpen = request.openUrl,
            onSubmit = request.submit,
            // The screen header above already carries the title; the block
            // repeating it printed «الاشتراك في رفيق Pro» twice.
            showTitle = false,
        )
        Spacer(Modifier.height(84.dp)) // + the 12dp gap above = 96dp clear of the floating R button
    }
}

/** Radio mark for plan/route rows: ring always, filled centre + check when chosen. */
@Composable
private fun RadioMark(selected: Boolean) {
    val p = LocalRafeeq.current
    Box(
        Modifier.size(22.dp)
            .background(if (selected) p.brand else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
            .border(2.dp, if (selected) p.brand else Color(0xFF8AA5A0), androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Text("✓", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}
