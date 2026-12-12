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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText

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
    val sub = p.mutedText
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        color = p.cardSurface,
        // The panel and its backdrop are the same paper colour, so the panel had no edge at all and the guide read as a
        // blank screen with words at the bottom. A shadow is the whole fix: the panel now sits above the page instead
        // of merging into it, and the backdrop stays opaque so nothing behind the guide becomes readable.
        shadowElevation = 24.dp
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 32.dp).heightIn(max = 560.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(50)).background(if (dark) p.nightLine else p.line))
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(t.title, fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.Bold, color = ink)
                    Text(t.subtitle, Modifier.padding(top = 4.dp), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = sub)
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(if (dark) p.night else p.paper).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.lucide_x), "إغلاق", Modifier.size(16.dp), tint = p.mutedText)
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                t.steps.forEachIndexed { i, step ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.padding(top = 2.dp).size(24.dp).clip(CircleShape).background(if (dark) p.brand.copy(alpha = 0.2f) else p.mintWash), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.brand)
                        }
                        Text(step, Modifier.weight(1f), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = p.onCardText)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(16.dp)).background(p.brand).clickable(onClick = onDismiss).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                Text("فهمت", fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = Color.White)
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
    var open by rememberSaveable(tab) { mutableStateOf(false) }
    LaunchedEffect(tab) {
        if (data == null) open = false else {
            val seen = TutorialState.seen(store, data.tab)
            open = !seen
            if (!seen) TutorialState.markSeen(store, data.tab)
        }
    }
    LaunchedEffect(openSignal) { if (openSignal > 0 && data != null) open = true }
    if (data != null && open) androidx.compose.ui.window.Dialog(onDismissRequest = { open = false }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        // A real modal, not a veil: at 55% black the screen's own text read through the guide and the two were
        // legible at once. The backdrop is the app's own surface colour, fully opaque, so nothing behind it is
        // readable while the guide is open - it still closes on any touch, and it still appears once.
        val backdrop = if (eg.rafeeq.app.ui.theme.LocalIsDark.current) eg.rafeeq.app.ui.theme.LocalRafeeq.current.night
        else eg.rafeeq.app.ui.theme.LocalRafeeq.current.paper
        Box(Modifier.fillMaxSize().background(backdrop).clickable { open = false }.navigationBarsPadding(), contentAlignment = Alignment.BottomCenter) {
            TutorialPanel(data, { open = false }, Modifier.widthIn(max = 448.dp).clickable(enabled = false) {})
        }
    }
}
