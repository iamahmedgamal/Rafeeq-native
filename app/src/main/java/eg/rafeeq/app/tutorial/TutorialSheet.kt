package eg.rafeeq.app.tutorial

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/** First-visit guide state, under the legacy keys `rfq_tut_<tab>`. */
object TutorialState {
    fun key(tab: String) = "rfq_tut_$tab"
    fun seen(store: KeyValueStore, tab: String) = store.get(key(tab)) == "1"
    fun markSeen(store: KeyValueStore, tab: String) { store.set(key(tab), "1") }
}

/** The guide panel itself (SectionTutorial.jsx 160-185). */
@Composable
fun TutorialPanel(t: Tutorial, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) Color.White else p.nile
    val sub = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp), color = if (dark) p.night2 else Color.White) {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 20.dp).heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(50)).background(if (dark) p.nightLine else p.line))
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(t.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ink)
                    Text(t.subtitle, Modifier.padding(top = 4.dp), fontSize = 13.sp, lineHeight = 24.sp, color = sub)
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(if (dark) p.night else p.paper).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.lucide_x), "إغلاق", Modifier.size(16.dp), tint = if (dark) Color(0xFFE2E8F0) else Color(0xFF475569))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                t.steps.forEachIndexed { i, step ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.padding(top = 2.dp).size(24.dp).clip(CircleShape).background(if (dark) p.brand.copy(alpha = 0.2f) else p.mintWash), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.brand)
                        }
                        Text(step, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 24.sp, color = if (dark) Color(0xFFE2E8F0) else Color(0xFF0F172A))
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(16.dp)).background(p.brand).clickable(onClick = onDismiss).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Text("فهمت", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/**
 * Opens the section guide on the first visit (and marks it seen then, as the legacy does), and again whenever
 * [openSignal] increases (the app-bar help button).
 */
@Composable
fun TutorialHost(tab: String?, store: KeyValueStore, openSignal: Int = 0, healthFeatures: Boolean = true) {
    val data = TutorialData.get(tab, healthFeatures)
    var open by remember(tab) { mutableStateOf(false) }
    LaunchedEffect(tab) {
        if (data == null) open = false else {
            val seen = TutorialState.seen(store, data.tab)
            open = !seen
            if (!seen) TutorialState.markSeen(store, data.tab)
        }
    }
    LaunchedEffect(openSignal) { if (openSignal > 0 && data != null) open = true }
    if (data != null && open) androidx.compose.ui.window.Dialog(onDismissRequest = { open = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { open = false }, contentAlignment = Alignment.BottomCenter) {
            TutorialPanel(data, { open = false }, Modifier.widthIn(max = 448.dp).clickable(enabled = false) {})
        }
    }
}
