package eg.rafeeq.app.services.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.ServiceChecklist
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText

/**
 * The one checklist (Ahmed, 19 Dec; shape from Muse): search and categories on top, then one
 * collapsed card per service with its counter «جهّزت X من Y». A card opens on its papers (tickable),
 * its steps and its fees.
 *
 * It draws the catalogue that is already bundled — no new data, no network — and it ticks the same
 * stored ticks the service detail screen keeps, so a paper ticked here reads ticked there.
 */
@Composable
fun ServiceChecklistScreen(catalog: List<GovernmentService>, services: AppServices, nav: Nav) {
    val p = LocalRafeeq.current
    var have by remember { mutableStateOf(loadDocHave(services)) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    val sources = remember(catalog) {
        catalog.map { it.source }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val filtered = remember(catalog, query, source) {
        val q = query.trim()
        catalog.filter { service ->
            (source == null || service.source == source) &&
                (q.isBlank() || service.name.contains(q, ignoreCase = true) ||
                    service.source.contains(q, ignoreCase = true))
        }
    }
    val withPapers = remember(catalog) { catalog.count { it.documents.isNotEmpty() } }
    val allTicked = remember(have, catalog) { ServiceChecklist.finished(catalog, have).size }

    ScreenScaffold(TransitServicesChrome.tr("تشيك ليست"), nav, scroll = false, bottomClearance = false) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
            ) {
                item {
                    Text(
                        TransitServicesChrome.tr("أوراق كل خدمة في مكان واحد. علّم اللي جهّزته، والباقي يفضل قدامك."),
                        fontSize = RafeeqType.caption,
                        color = p.mutedText,
                    )
                    Spacer(Modifier.height(RafeeqSpacing.sm))
                    Text(
                        TransitServicesChrome.tr("{done} من {total} خدمة ورقها كامل", mapOf(
                            "done" to allTicked,
                            "total" to withPapers,
                        )),
                        fontSize = RafeeqType.caption,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                item {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                        singleLine = true, shape = RoundedCornerShape(FusionTokens.ticketRadius),
                        placeholder = { Text(TransitServicesChrome.tr("دوّر على خدمة"), fontSize = RafeeqType.caption) },
                        leadingIcon = {
                            Icon(
                                painterResource(R.drawable.lucide_search),
                                contentDescription = TransitServicesChrome.tr("بحث"),
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
                        item {
                            RfChip(TransitServicesChrome.tr("الكل"), selected = source == null, onClick = { source = null })
                        }
                        items(sources, key = { it }) { s ->
                            RfChip(s, selected = source == s, onClick = { source = if (source == s) null else s })
                        }
                    }
                }
                items(filtered, key = { it.id }) { service ->
                    val total = service.documents.size
                    val done = ServiceChecklist.doneCount(service, have)
                    val open = openId == service.id
                    RfCard(Modifier.fillMaxWidth(), onClick = { openId = if (open) null else service.id }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(service.name, fontSize = RafeeqType.body, fontWeight = FontWeight.SemiBold)
                                Text(
                                    when {
                                        total == 0 -> TransitServicesChrome.tr("مرجع — مفيش أوراق مطلوبة")
                                        done == total -> TransitServicesChrome.tr("جهّزت {done} من {total} · الورق كله متعلّم عليه", mapOf("done" to done, "total" to total))
                                        else -> TransitServicesChrome.tr("جهّزت {done} من {total}", mapOf("done" to done, "total" to total))
                                    },
                                    fontSize = RafeeqType.caption,
                                    color = p.mutedText,
                                )
                            }
                            if (total > 0) Text(
                                ServiceChecklist.percent(done, total).toString() + "%",
                                fontSize = RafeeqType.caption,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (open) {
                            if (service.documents.isNotEmpty()) {
                                Spacer(Modifier.height(RafeeqSpacing.sm))
                                SectionTitle(TransitServicesChrome.tr("الأوراق المطلوبة"))
                                service.documents.forEach { doc ->
                                    val key = ServiceChecklist.docKey(service.id, doc)
                                    val checked = have[key] == true
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = FusionTokens.minTarget)
                                            .toggleable(value = checked, role = Role.Checkbox) {
                                                have = have + (key to !checked)
                                                saveDocHave(services, have)
                                            }
                                            .padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(checked = checked, onCheckedChange = null)
                                        Spacer(Modifier.width(RafeeqSpacing.sm))
                                        Text(
                                            doc,
                                            fontSize = RafeeqType.caption,
                                            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                            textDecoration = if (checked) TextDecoration.LineThrough else null,
                                            color = if (checked) p.mutedText else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                            if (service.steps.isNotEmpty()) {
                                Spacer(Modifier.height(RafeeqSpacing.sm))
                                SectionTitle(TransitServicesChrome.tr("الخطوات"))
                                service.steps.forEachIndexed { i, step ->
                                    Text(
                                        "${i + 1}. $step",
                                        fontSize = RafeeqType.caption,
                                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                }
                            }
                            if (service.fees.isNotEmpty()) {
                                Spacer(Modifier.height(RafeeqSpacing.sm))
                                SectionTitle(TransitServicesChrome.tr("الرسوم"))
                                service.fees.forEach { fee ->
                                    Text(
                                        fee.label + (fee.price?.let { " — " + it } ?: ""),
                                        fontSize = RafeeqType.caption,
                                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                                        modifier = Modifier.padding(vertical = 2.dp),
                                    )
                                }
                            }
                            if (service.noDocsLine.isNotBlank()) {
                                Spacer(Modifier.height(RafeeqSpacing.sm))
                                Text(
                                    service.noDocsLine,
                                    fontSize = RafeeqType.caption,
                                    color = p.mutedText,
                                )
                            }
                            Spacer(Modifier.height(RafeeqSpacing.sm))
                            Text(
                                TransitServicesChrome.tr("المصدر") + ": " + (service.sourceTitle.ifBlank { service.source }),
                                fontSize = RafeeqType.caption,
                                color = p.mutedText,
                            )
                        }
                    }
                }
            }
        }
    }
}
