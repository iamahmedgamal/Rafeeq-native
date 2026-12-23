package eg.rafeeq.app.tutorial

import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.i18n.HomeProfileChrome
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import eg.rafeeq.app.ui.theme.RafeeqRadius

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
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(topStart = RafeeqRadius.sheet, topEnd = RafeeqRadius.sheet), color = p.cardSurface) {
        // Wrap-content height: the old heightIn(max=560) + weighted scroll
        // column stretched the sheet to a half-empty white block and pushed
        // «فهمت» off the bottom (vault, video 2026-12-14).
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 24.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(50)).background(if (dark) p.nightLine else p.line))
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    // One heading, not two (muse, 23 Dec): the panel's title repeated the section name that is
                    // already on screen behind it, so the guide leads with what it is about instead.
                    Text(HomeProfileChrome.tr(t.subtitle), fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.Bold, color = ink)
                }
                Box(Modifier.size(48.dp).clickable(onClick = onDismiss).semantics(mergeDescendants = true) { contentDescription = HomeProfileChrome.tr("إغلاق") }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(if (dark) p.night else p.paper), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.rf_x), null, Modifier.size(16.dp), tint = p.mutedText)
                    }
                }
            }
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                t.steps.forEachIndexed { i, step ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.padding(top = 2.dp).size(24.dp).clip(CircleShape).background(if (dark) p.brand.copy(alpha = 0.2f) else p.mintWash), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.brand)
                        }
                        Text(HomeProfileChrome.tr(step), Modifier.weight(1f), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = p.onCardText)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(RafeeqRadius.row)).background(p.brand).clickable(onClick = onDismiss).padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                Text(ExpensesChrome.tr("فهمت"), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

/**
 * Opens the section guide on the first visit (and marks it seen then, as the legacy does), and again whenever
 * [openSignal] increases (the app-bar help button).
 *
 * Not a Dialog: a dialog window covers the whole screen including the tab bar, so a tap aimed at a tab
 * landed on «فهمت» (or the backdrop) and the person could not leave the section until they dismissed the
 * guide. This renders as an overlay inside the caller's content area instead — AppHost bounds it to the
 * Scaffold content padding, above the tab bar — so the tabs stay visible and their taps reach them.
 * First-visit behaviour is unchanged: shown once, marked seen when shown.
 */
@Composable
fun TutorialHost(
    tab: String?,
    store: KeyValueStore,
    openSignal: Int = 0,
    healthFeatures: Boolean = false,
    modifier: Modifier = Modifier,
    onOpenChange: (Boolean) -> Unit = {},
) {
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
    val showing = data != null && open
    LaunchedEffect(showing) { onOpenChange(showing) }
    // The dialog used to own the back press; the overlay keeps that: back closes the guide first.
    androidx.activity.compose.BackHandler(enabled = showing) { open = false }
    if (data != null && open) {
        // Not a Dialog (report39): a dialog window covers the tab bar and
        // eats the tab tap. AppHost bounds the overlay above the tab bar.
        // Keep the section visible for context; TutorialPanel owns its opaque surface.
        // 0.45 (muse and Gemini, 23 Dec): at 0.78 the section behind read as a black screen, and the item said the
        // guide must not hide what it explains. The panel keeps its own opaque surface, so its words stay legible.
        val backdrop = Color.Black.copy(alpha = 0.45f)
        // The guide does not hold the screen (main, 22 Dec: «يتقفل بأي لمسة وميغطّيش المحتوى»). Every tap closes it -
        // the dimmed area and the panel's own body - so nobody has to find «فهمت» to get back to their work. The
        // panel keeps its own opaque surface so its words stay legible over whatever is behind.
        Box(modifier.fillMaxSize().background(backdrop).clickable { open = false }, contentAlignment = Alignment.BottomCenter) {
            TutorialPanel(data, { open = false }, Modifier.widthIn(max = 448.dp).clickable { open = false })
        }
    }
}
