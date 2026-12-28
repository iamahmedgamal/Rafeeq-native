package eg.rafeeq.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.storage.HomeLayout
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.rfSwitchColors
import eg.rafeeq.app.ui.theme.*

internal fun Boolean.homeText(ar: String, en: String): String = if (this) en else ar

data class HomeLink(val label: String, val target: String)

internal fun shortcuts(section: String, english: Boolean): List<HomeLink> {
    fun link(ar: String, en: String, target: String) = HomeLink(english.homeText(ar, en), target)
    return when (section) {
        "services" -> listOf(
            link("بطاقة الرقم القومي", "National ID", "service:id-card"),
            link("جواز السفر", "Passport", "service:passport"),
            link("قائمة أوراقك", "Your checklist", "services:services-checklist"),
        )
        "transit" -> listOf(
            link("القطارات", "Trains", "transit:trains"),
            link("المترو", "Metro", "transit:metro"),
            link("سوبر جيت", "SuperJet", "transit:intercity"),
        )
        "worship" -> listOf(
            link("المصحف", "Quran", "worship:quran"),
            link("الأذكار", "Adhkar", "worship:adhkar"),
            link("القبلة", "Qibla", "worship:qibla"),
        )
        "products" -> listOf(
            link("امسح الباركود", "Scan barcode", "products:scan"),
            link("منتجات ليها بدائل", "Products with alternatives", "products:alternatives"),
        )
        "expenses" -> listOf(
            link("سجّل مصروف", "Add expense", "expenses:add"),
            link("ملخص الشهر", "Monthly overview", "expenses"),
        )
        "vault" -> listOf(
            link("إضافة مستند", "Add document", "vault:add"),
            link("مستنداتي", "My documents", "vault"),
        )
        else -> emptyList()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HomeControls(
    section: String?,
    cards: List<HomeCard>,
    disabled: Set<String>,
    prefs: HomeLayout,
    english: Boolean,
    save: (HomeLayout) -> Unit,
    close: () -> Unit,
    open: (String) -> Unit,
) {
    val p = LocalRafeeq.current
    val ink = if (LocalIsDark.current) Color.White else p.nile
    val options = listOf(
        "expenses" to english.homeText("كارت المصروفات", "Expense card"),
        "vault" to english.homeText("الخزنة", "Vault"),
        "community" to english.homeText("اسأل مجرب", "Community"),
        "today" to english.homeText("ملخص النهارده", "Today's overview"),
        "cards" to english.homeText("بطاقة اليوم", "Daily card"),
        "strip" to english.homeText("الطقس وسعر الدولار", "Weather and USD"),
    ).filterNot { it.first in disabled }
    val focused = cards.find { it.id == section }
    val entry = options.find { it.first == section }
    val all = section == null
    val title = focused?.title ?: entry?.second ?: english.homeText("خصّص الرئيسية", "Customize home")
    val links = if (focused != null || entry != null) shortcuts(section.orEmpty(), english) else emptyList()
    ModalBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.cardSurface,
        contentColor = ink,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = RafeeqSpacing.lg)) {
            Text(title, fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = ink)
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth(), contentPadding = PaddingValues(vertical = 12.dp)) {
                items(links, key = { "go:" + it.target }) { item ->
                    Text(item.label, color = if (LocalIsDark.current) p.mint else p.brandText,
                        fontSize = RafeeqType.body, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) {
                            close()
                            open(item.target)
                        }.wrapContentHeight())
                }
                items(options.filter { all || it.first == section }, key = { it.first }) { (id, name) ->
                    VisibilityOption(name, prefs.visible(id)) { save(prefs.toggleHidden(id)) }
                }
                if (all) item {
                    Text(english.homeText("الأقسام", "Sections"), fontSize = RafeeqType.body,
                        color = ink, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
                }
                items(cards.filter { all || it.id == section }, key = { it.id }) { card ->
                    val id = card.id
                    if (id != "emergency") {
                        VisibilityOption(card.title, prefs.visible(id)) { save(prefs.toggleHidden(id)) }
                    } else if (all) {
                        Text(card.title, color = ink, fontSize = RafeeqType.body, modifier = Modifier.padding(vertical = 12.dp))
                    }
                    if (prefs.visible(id)) {
                        FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            RfChip(english.homeText("تثبيت فوق", "Pin to top"), id in prefs.pinned,
                                onClick = { save(prefs.togglePin(id)) })
                            RfChip(english.homeText("كارت عريض", "Full width"), id in prefs.wide,
                                onClick = { save(prefs.toggleWidth(id)) })
                        }
                    }
                }
            }
            RfButton(english.homeText("تم", "Done"), onClick = close,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
        }
    }
}

@Composable
private fun VisibilityOption(label: String, visible: Boolean, toggle: () -> Unit) {
    val p = LocalRafeeq.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .toggleable(visible, role = Role.Switch, onValueChange = { toggle() }), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), fontSize = RafeeqType.body,
            color = if (LocalIsDark.current) Color.White else p.nile)
        Switch(visible, onCheckedChange = null, colors = rfSwitchColors())
    }
}
