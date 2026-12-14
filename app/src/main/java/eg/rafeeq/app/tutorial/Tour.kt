package eg.rafeeq.app.tutorial

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText

/** The quick tour (App.jsx 930-957), HEALTH_FEATURES off. Stored under `tour_done`. */
data class TourStep(val title: String, val desc: String)

object TourData {
    const val KEY = "tour_done"
    val STEPS = listOf(
        TourStep("خلص ورقك ومشاويرك", "أوراق الخدمات الحكومية، أقرب مكتب، وطرق المترو والقطارات."),
        TourStep("صلاتك ومصحفك", "مصحف أوفلاين بعد أول تحميل، مواقيت الصلاة، وإذاعة القرآن."),
        TourStep("اسأل مجرب", "اسم مستخدم، تجارب الناس، وتعليقات ونقاط."),
        TourStep("حساباتك ومستنداتك", "حاسبة فواتير الكهرباء والمياه، وخزنة مستنداتك المحلية."),
        TourStep("شكل التطبيق", "ثيمات ألوان، وضع فاتح وغامق، وإعدادات حسابك وإشعاراتك."),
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
    Surface(modifier.widthIn(max = 384.dp).fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = eg.rafeeq.app.ui.theme.rafeeqCard(), shadowElevation = 12.dp) {
        Column(Modifier.padding(24.dp)) {
            Text("جولة سريعة (${step.coerceIn(0, TourData.STEPS.lastIndex) + 1} / ${TourData.STEPS.size})", Modifier.padding(bottom = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.brand)
            Text(cur.title, Modifier.padding(bottom = 8.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ink)
            Text(cur.desc, Modifier.padding(bottom = 20.dp), fontSize = 14.sp, lineHeight = 28.sp, color = p.mutedText)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("تخطي", Modifier.clickable(onClick = onClose).padding(horizontal = 8.dp, vertical = 8.dp), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.mutedText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (step > 0) Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (dark) p.night else p.paper).clickable { onStep(step - 1) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("اللي فات", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink)
                    }
                    val last = step == TourData.STEPS.lastIndex
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(p.brand).clickable { if (last) onClose() else onStep(step + 1) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(if (last) "يلا نبدأ" else "التالي", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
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
