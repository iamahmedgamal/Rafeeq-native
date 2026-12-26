@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.tutorial

import eg.rafeeq.app.ui.theme.RafeeqType
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** The quick tour (App.jsx 930-957), HEALTH_FEATURES off. Stored under `tour_done`. */
data class TourStep(val title: String, val desc: String)

object TourData {
    const val KEY = "tour_done"
    // First-time-user review (2026-12-17): the old steps never mentioned
    // the two things a new person actually stares at — the search box and
    // the Ask Rafeeq entry — and «اسم مستخدم» read as an instruction
    // with no context. Emergency and products were missing too.
    val STEPS = listOf(
        TourStep("دوّر من فوق", "خانة البحث اللي في أول الرئيسية بتلاقي أي خدمة أو منتج أو محطة أو سورة. والكبسولة المكتوب عليها «اسأل رفيق» تحت على اليمين — اضغطها واكتب سؤالك وهيجاوبك."),
        TourStep("خلّص ورقك", "أوراق الخدمات الحكومية ورسومها وأقرب مكتب، وطرق المترو والقطارات والسوبر جيت، وأرقام الطوارئ من قسم «النجدة»."),
        TourStep("صلاتك ومصحفك", "مواقيت الصلاة على مكانك، مصحف بيتحمّل أول مرة وبعدها يشتغل من غير نت، أذكار وإذاعة قرآن."),
        TourStep("اسأل مجرب ودليل المنتجات", "اسأل ناس جرّبت الخدمة قبلك، وابحث عن أي منتج بالاسم أو امسح الباركود عشان تشوف بدائله."),
        TourStep("حساباتك ومستنداتك", "سجّل مصروفاتك، احسب فاتورة الكهرباء والمياه، واحفظ مستنداتك في الخزنة على جهازك. وشكل التطبيق وإشعاراتك من «حسابي»."),
    )
    fun done(store: KeyValueStore) = store.get(KEY) == "1"
    fun markDone(store: KeyValueStore) { store.set(KEY, "1") }
}

@Composable
fun TourPanel(step: Int, onClose: () -> Unit, onStep: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val cur = TourData.STEPS[step.coerceIn(0, TourData.STEPS.lastIndex)]
    val ink = p.onCardText
    Surface(modifier.widthIn(max = 384.dp).fillMaxWidth(), shape = RoundedCornerShape(RafeeqRadius.sheet), color = eg.rafeeq.app.ui.theme.rafeeqCard(), shadowElevation = 1.dp) {
        Column(Modifier.padding(24.dp)) {
            Text(HomeProfileChrome.tr("جولة سريعة ({n} / {total})", mapOf("n" to step.coerceIn(0, TourData.STEPS.lastIndex) + 1, "total" to TourData.STEPS.size)), Modifier.padding(bottom = 4.dp), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
            Text(HomeProfileChrome.tr(cur.title), Modifier.padding(bottom = 8.dp), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = ink)
            Text(HomeProfileChrome.tr(cur.desc), Modifier.padding(bottom = 20.dp), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = p.mutedText)
            // 44dp targets with a button role: these were 12sp text with
            // 8dp padding (~32dp tall, no semantics) — the first controls a
            // new user ever taps were the smallest in the app.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).clickable(onClick = onClose)
                    .semantics { role = androidx.compose.ui.semantics.Role.Button }
                    .padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                    Text(HomeProfileChrome.tr("تخطّي"), fontSize = RafeeqType.label, fontWeight = FontWeight.SemiBold, color = p.mutedText)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (step > 0) Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(if (dark) p.night else p.paper).clickable { onStep(step - 1) }
                        .semantics { role = androidx.compose.ui.semantics.Role.Button }
                        .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text(HomeProfileChrome.tr("اللي فات"), fontSize = RafeeqType.label, fontWeight = FontWeight.Bold, color = ink)
                    }
                    val last = step == TourData.STEPS.lastIndex
                    Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(p.brand).clickable { if (last) onClose() else onStep(step + 1) }
                        .semantics { role = androidx.compose.ui.semantics.Role.Button }
                        .padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text(if (last) HomeProfileChrome.tr("يلا نبدأ") else HomeProfileChrome.tr("التالي"), fontSize = RafeeqType.label, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun TourDialog(step: Int, onStep: (Int) -> Unit, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) { TourPanel(step, onClose, onStep) }
}
