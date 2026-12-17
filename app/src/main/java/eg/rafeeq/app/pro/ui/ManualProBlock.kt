package eg.rafeeq.app.pro.ui

import eg.rafeeq.app.i18n.ProTravelChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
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
    var shotMsg by remember { mutableStateOf("") }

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
            Text(ProTravelChrome.tr("1 · اختر الباقة"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = mpInk())
            // The plans. One tap selects, and the price is the plan's own number, never a computed one.
            plans.forEach { pl ->
                val selected = pl.id == planId
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) p.brand.copy(alpha = if (dark) 0.18f else 0.08f) else mpPaper(),
                    border = BorderStroke(1.dp, if (selected) p.brand else mpLine()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = !busy) { planId = pl.id }.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(ProTravelChrome.tr(pl.label), Modifier.weight(1f).padding(end = 8.dp), fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = mpInk())
                        Text(pl.priceText, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selected) p.brand else mpInk())
                    }
                }
            }

            if (routes.isEmpty()) {
                // No links from the dashboard yet: say that, and show no button that goes nowhere.
                Text(ProTravelChrome.tr(ManualPro.ROUTES_MISSING), fontSize = 12.sp, lineHeight = 20.sp, color = p.warning)
            } else {
                Text(ProTravelChrome.tr("2 · ادفع بالطريقة اللي تناسبك"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = mpInk())
                routes.forEach { r ->
                    val selected = r.id == methodId
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) p.brand.copy(alpha = if (dark) 0.18f else 0.08f) else mpPaper(),
                        border = BorderStroke(1.dp, if (selected) p.brand else mpLine()),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = !busy) { methodId = r.id }.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = RoundedCornerShape(10.dp), color = Color.White, modifier = Modifier.size(42.dp)) {
                                Image(
                                    // InstaPay first and exact: «إنستاباي» contains «باي», so a bare
                                    // contains("باي") check dressed the InstaPay row in PayPal's logo
                                    // (Instinct screenshot, 17 Dec 2026). Only «باي بال» means PayPal.
                                    painterResource(
                                        when {
                                            r.id.contains("instapay", true) || r.label.contains("InstaPay", true) || r.label.contains("إنستاباي") -> R.drawable.instapay_logo
                                            r.id.contains("paypal", true) || r.label.contains("PayPal", true) || r.label.contains("باي بال") -> R.drawable.paypal_logo
                                            else -> R.drawable.instapay_logo
                                        }
                                    ),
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
                            Text(ProTravelChrome.tr("افتح الرابط ↗"), Modifier.clickable { onOpen(r.url) }.padding(horizontal = 6.dp, vertical = 6.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.brand)
                        }
                    }
                }
            }

            Text(ProTravelChrome.tr("3 · ارفع صورة التحويل"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = mpInk())
            // The screenshot. One image, the transfer itself.
            Surface(
                shape = RoundedCornerShape(12.dp), color = mpPaper(), border = BorderStroke(1.dp, mpLine()),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !busy) {
                        scope.launch {
                            when (val picked = picker.pick()) {
                                is ScreenshotPick.Ok -> { shot = picked; shotMsg = "" }
                                // A cancelled or unreadable pick never throws away
                                // an image that was already ready to send.
                                ScreenshotPick.TooBig -> if (shot == null) shotMsg = ProTravelChrome.tr(ManualPro.TOO_BIG)
                                ScreenshotPick.Failed -> if (shot == null) shotMsg = ProTravelChrome.tr(ManualPro.PICK_FAILED)
                            }
                        }
                    }.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        shot?.let { ProTravelChrome.tr("الصورة جاهزة · {size}", mapOf("size" to ManualPaymentRules.bytesLabel(it.bytes))) } ?: ProTravelChrome.tr("ارفع صورة التحويل"),
                        Modifier.weight(1f).padding(end = 8.dp),
                        fontSize = 12.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = mpInk()
                    )
                    Text(if (shot == null) ProTravelChrome.tr("اختار صورة ↑") else ProTravelChrome.tr("غيّر"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.brand)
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
                // The floating R is physical bottom-right in both languages (AskFab forces LTR), so
                // the 64dp lane beside it must be physical right too: padding(start) was right in RTL
                // and put the lane on the left in English, under the R (Muse, 17 Dec 2026).
                // Still read through the kit helper: it is the same 64dp in a release build, and a
                // debug build can photograph the lane at 0 for a before/after on one hash (9 Dec rule).
                modifier = Modifier.fillMaxWidth().padding(PaddingValues.Absolute(right = eg.rafeeq.app.ui.kit.fabLaneDp().dp)).heightIn(min = 44.dp),
                shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, disabledContainerColor = Color.Transparent)
            ) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp)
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
            .padding(eg.rafeeq.app.ui.theme.RafeeqSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(eg.rafeeq.app.ui.theme.RafeeqSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                ProTravelChrome.tr("رجوع"),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = LocalRafeeq.current.brand,
                modifier = Modifier.clickable { onBack() }.padding(horizontal = 8.dp, vertical = 10.dp),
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
        Spacer(Modifier.height(96.dp)) // clear of the floating R button
    }
}
