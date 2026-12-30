package eg.rafeeq.app.tutorial

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.storage.HomeOrderStore
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.home.HomeModel
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqRadius
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.worship.PrayerCities
import eg.rafeeq.app.worship.ui.WorshipCache
import kotlinx.coroutines.launch

/**
 * The first-run guide (Ahmed, 30 Dec 2026): three light screens - the city, the sections that matter to you, then the
 * permissions with the reason for each (the existing [PermsScreen]). Every screen can be skipped, and skipping writes
 * nothing, so a skipped guide leaves the app exactly as it was before the guide existed: Cairo, the default order.
 */
object FirstRunSetup {
    /** Writes the city only when the person chose one; untouched Cairo keeps the old "no preference" state. */
    fun saveCity(store: KeyValueStore, gps: Boolean, cityKey: String?) {
        when {
            gps -> { store.set(WorshipCache.CITY_MODE_KEY, "auto"); store.set(WorshipCache.CITY_KEY, "Cairo") }
            cityKey != null -> { store.set(WorshipCache.CITY_MODE_KEY, "manual"); store.set(WorshipCache.CITY_KEY, cityKey) }
        }
    }

    /** The picked sections lead the home, in the order they were picked; the rest follow in the default order. */
    fun orderFor(picked: List<String>, all: List<String>): List<String> =
        picked.filter { it in all }.distinct().let { it + all.filter { id -> id !in it } }

    fun saveSections(store: KeyValueStore, picked: List<String>, all: List<String>) {
        if (picked.isEmpty()) return
        HomeOrderStore.choose(store, orderFor(picked, all))
    }
}

@Composable
private fun SetupFrame(
    filled: Int,
    title: String,
    note: String,
    primary: String,
    onPrimary: () -> Unit,
    onSkip: () -> Unit,
    primaryEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val p = LocalRafeeq.current
    Column(
        Modifier.fillMaxSize().background(scheme.background).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = RafeeqSpacing.lg).padding(vertical = RafeeqSpacing.lg),
    ) {
        Row(Modifier.fillMaxWidth().widthIn(max = 480.dp).align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.ic_rafeeq_logo), null, Modifier.size(40.dp).clip(RoundedCornerShape(RafeeqRadius.row)))
            Spacer(Modifier.width(RafeeqSpacing.md))
            // Three segments, one per screen of the guide; the permissions screen is the third.
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                repeat(3) { i ->
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50)).background(if (i < filled) p.brand else p.dividerLine))
                }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().widthIn(max = 480.dp).align(Alignment.CenterHorizontally)
                .verticalScroll(rememberScrollState()).padding(top = RafeeqSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
        ) {
            Text(title, fontSize = RafeeqType.heading, fontWeight = FontWeight.Bold, color = scheme.onSurface)
            Text(note, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = p.mutedText)
            Spacer(Modifier.height(RafeeqSpacing.sm))
            content()
        }
        Row(
            Modifier.fillMaxWidth().widthIn(max = 480.dp).align(Alignment.CenterHorizontally).padding(top = RafeeqSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
        ) {
            RfButtonSecondary(HomeProfileChrome.tr("تخطّي"), onSkip, Modifier.weight(1f))
            RfButton(primary, onPrimary, Modifier.weight(1f), enabled = primaryEnabled)
        }
    }
}

/** A tappable choice with an icon: one shape for the city options and the section tiles. */
@Composable
private fun ChoiceTile(text: String, icon: Int?, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val p = LocalRafeeq.current
    val shape = RoundedCornerShape(RafeeqRadius.control)
    Row(
        modifier.clip(shape)
            .background(if (selected) scheme.primary.copy(alpha = 0.12f) else scheme.surface)
            .border(BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) scheme.primary else p.dividerLine), shape)
            .semantics { this.selected = selected }
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = RafeeqSpacing.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm),
    ) {
        if (icon != null) Icon(painterResource(icon), null, tint = if (selected) scheme.primary else scheme.onSurface, modifier = Modifier.size(20.dp))
        Text(
            text, fontSize = RafeeqType.body, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirstRunCity(services: AppServices, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var gps by remember { mutableStateOf(false) }
    var city by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    SetupFrame(
        filled = 1,
        title = HomeProfileChrome.tr("أهلًا بيك في رفيق. مدينتك فين؟"),
        note = HomeProfileChrome.tr("عشان مواقيت الصلاة والأذان والأذكار تيجي على وقت مدينتك. تقدر تغيّرها بعدين من «صلاتك»."),
        primary = HomeProfileChrome.tr("كمّل"),
        onPrimary = { FirstRunSetup.saveCity(services.store, gps, city); onDone() },
        onSkip = onDone,
        primaryEnabled = !busy,
    ) {
        ChoiceTile(HomeProfileChrome.tr("حسب موقعي (GPS)"), R.drawable.rf_transport_map_pin, gps, Modifier.fillMaxWidth()) {
            if (gps) { gps = false; return@ChoiceTile }
            scope.launch {
                busy = true
                try { if (services.location.requestPermission()) { gps = true; city = null } } finally { busy = false }
            }
        }
        Text(HomeProfileChrome.tr("أو اختار محافظتك"), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = LocalRafeeq.current.mutedText)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            PrayerCities.CITIES.forEach { (key, label) ->
                val on = !gps && (city ?: "Cairo") == key
                ChoiceTile(label, null, on) { gps = false; city = key }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirstRunSections(services: AppServices, onDone: () -> Unit) {
    val cards = remember { HomeModel.defaultCards(services.flags.healthFeatures).filter { it.id != "emergency" } }
    var picked by remember { mutableStateOf(listOf<String>()) }
    SetupFrame(
        filled = 2,
        title = HomeProfileChrome.tr("إيه اللي يهمك أكتر؟"),
        note = HomeProfileChrome.tr("اختار الأقسام اللي بتستخدمها، وهنحطها في أول الرئيسية. الباقي موجود برضه، وتقدر ترتّب كل حاجة بعدين."),
        primary = if (picked.isEmpty()) HomeProfileChrome.tr("كمّل") else HomeProfileChrome.tr("كمّل ({n})", mapOf("n" to picked.size)),
        onPrimary = { FirstRunSetup.saveSections(services.store, picked, cards.map { it.id }); onDone() },
        onSkip = onDone,
    ) {
        // Two equal columns, not a flow of pills (seen on the emulator, 30 Dec): the tiles line up as a grid.
        // One column once the phone's font is enlarged: half a screen broke «المصروفات» in the middle of the word.
        val columns = if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f) 1 else 2
        cards.chunked(columns).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                pair.forEach { card ->
                    ChoiceTile(card.title, card.icon, card.id in picked, Modifier.weight(1f)) {
                        picked = if (card.id in picked) picked - card.id else picked + card.id
                    }
                }
                if (pair.size < columns) Spacer(Modifier.weight(1f))
            }
        }
    }
}
