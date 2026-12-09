package eg.rafeeq.app.services.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.services.GovernmentService
import eg.rafeeq.app.services.ServiceCaseFlows
import eg.rafeeq.app.services.ServiceCatalog
import eg.rafeeq.app.services.ServiceFee
import eg.rafeeq.app.services.VARIANTS_NOTE
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

@Composable
fun ServicesScreen(services: AppServices, nav: Nav, route: String?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val catalog = remember { ServiceCatalog.load(context) }
    val selectedId = route?.takeIf { it.startsWith("service:") }?.removePrefix("service:")
    val selected = remember(catalog, selectedId) { catalog.firstOrNull { it.id == selectedId } }
    if (selected != null) ServiceDetail(selected, services, nav) else ServiceDirectory(catalog, nav)
}

@Composable
private fun ServiceDirectory(catalog: List<GovernmentService>, nav: Nav) {
    var query by remember { mutableStateOf("") }
    var entered by remember { mutableStateOf(false) }
    val dark = LocalIsDark.current
    val p = LocalRafeeq.current
    val filtered = remember(catalog, query) {
        if (query.isBlank()) catalog else catalog.filter {
            it.name.contains(query.trim(), ignoreCase = true) ||
                it.source.contains(query.trim(), ignoreCase = true)
        }
    }
    LaunchedEffect(Unit) { entered = true }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("خلّص ورقك", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(4.dp))
            Text("الإجراءات والأوراق والرسوم من مصادرها", fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = .65f))
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                singleLine = true, shape = RoundedCornerShape(16.dp),
                placeholder = { Text("دوّر على خدمة أو إجراء", fontSize = 12.sp) },
                leadingIcon = { Text("⌕", fontSize = 22.sp) }
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (query.isBlank()) "دليل الخدمات" else "نتائج البحث", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("${filtered.size} خدمة", fontSize = 12.sp, color = p.brand, fontWeight = FontWeight.Bold)
            }
        }
        if (catalog.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("بيانات الخدمات مش متاحة", fontWeight = FontWeight.Bold)
                Text("جرّب تفتح التطبيق بعد التحقق من ملفات البيانات.", fontSize = 12.sp)
            }
        } else if (filtered.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("ملقيناش خدمة بالاسم ده", fontWeight = FontWeight.Bold)
                Text("جرّب كلمة تانية أو اسم الجهة.", fontSize = 12.sp)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { service ->
                    AnimatedVisibility(visible = entered, enter = fadeIn() + slideInVertically(initialOffsetY = { 4 })) {
                        ServiceListCard(service) { nav.push("service:${service.id}") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceListCard(service: GovernmentService, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    RfCard(onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(service.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Polish (2026-12-10): the source title lived here — sources live only in
                // «مصادر المعلومات» in «حسابي». The card keeps the place of submission instead.
                if (service.office.isNotBlank()) Text(service.office, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val known = service.fees.count { it.price != null }
                if (known > 0) Text("رسوم منشورة داخل الدليل", fontSize = 12.sp, color = p.brand, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.width(10.dp))
            Text("‹", fontSize = 28.sp, color = p.brand)
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun ServiceDetail(service: GovernmentService, services: AppServices, nav: Nav) {
    val p = LocalRafeeq.current
    // Item 19 (2026-12-09): case first, then type, then checklist. The docs/steps/fees stay hidden until
    // a case is picked; a case with a `goto` navigates to its target service instead.
    val flow = ServiceCaseFlows.flowFor(service.id)
    var caseId by remember(service.id) { mutableStateOf<String?>(null) }
    var typeIdx by remember(service.id) { mutableStateOf(0) }
    val pickedCase = flow?.cases?.firstOrNull { it.id == caseId }
    val variant = pickedCase?.variantId?.let { ServiceCaseFlows.variantFor(service.id, it) }
    val casePicked = flow == null || pickedCase != null
    val docs = if (variant != null && variant.docs.isNotEmpty()) variant.docs else service.documents
    val steps = if (variant != null && variant.steps.isNotEmpty()) variant.steps else service.steps
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("رجوع", Modifier.clickable { nav.back() }, color = p.brand, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(14.dp))
            Text("تفاصيل الخدمة", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                RfCard {
                    Text(service.name, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Text(service.online.ifBlank { "راجع الجهة الرسمية لمعرفة طريقة التقديم." }, fontSize = 13.sp, lineHeight = 22.sp)
                    if (service.office.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("مكان التقديم", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.brand)
                        Text(service.office, fontSize = 12.sp, lineHeight = 20.sp)
                    }
                }
            }
            // Item 19 (2026-12-09): the case picker comes first. Until a case is picked, the papers,
            // steps and fees stay hidden — the base lists mix the cases together.
            if (flow != null) item {
                SectionTitle("اختار حالتك")
                RfCard {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        flow.cases.forEach { c ->
                            RfChip(c.label, selected = c.id == caseId, onClick = {
                                val v = c.variantId?.let { ServiceCaseFlows.variantFor(service.id, it) }
                                if (v?.goto != null) nav.push("service:${v.goto}")
                                else { caseId = c.id; typeIdx = 0 }
                            })
                        }
                    }
                    if (pickedCase == null) {
                        Spacer(Modifier.height(8.dp))
                        Text("اختار حالتك من فوق الأول، وبعدها تظهر الخطوات والأوراق المطلوبة لحالتك.", fontSize = 12.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(VARIANTS_NOTE, fontSize = 12.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f))
                }
            }
            // A case with no papers of its own shows its notice and nothing else (under-15 national ID:
            // no card is issued before 15 — the birth certificate is the document).
            // Instinct 2026-12-09, answer 3: hide «ضيف لمشاويري» while this notice-only state shows.
            // Native has no trips button on this screen at all (no trip basket is ported), so there is
            // nothing to hide here — if one is ever added, gate it on this same state.
            if (pickedCase != null && pickedCase.notice != null && pickedCase.hideDocs) item {
                RfCard { Text(pickedCase.notice, fontSize = 13.sp, lineHeight = 22.sp) }
            }
            if (casePicked && !(pickedCase != null && pickedCase.hideDocs)) {
                if (docs.isNotEmpty()) item {
                    SectionTitle("الأوراق المطلوبة")
                    RfCard {
                        docs.forEachIndexed { index, doc ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                                Text("${index + 1}.", color = p.brand, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Spacer(Modifier.width(8.dp))
                                Text(doc, fontSize = 12.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (steps.isNotEmpty()) item {
                    SectionTitle("تعمل إيه؟")
                    RfCard {
                        steps.forEachIndexed { index, step ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.size(24.dp).background(p.brand.copy(alpha = .12f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                    Text("${index + 1}", color = p.brand, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(9.dp))
                                Text(step, fontSize = 12.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (service.fees.isNotEmpty()) item {
                    SectionTitle("الرسوم المنشورة")
                    RfCard {
                        // The type step is the fee-options step: with several fee rows the user picks a type
                        // first and sees its price; with one row there is no type to pick.
                        if (service.fees.size > 1) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                service.fees.forEachIndexed { i, fee ->
                                    RfChip(fee.label, selected = i == typeIdx, onClick = { typeIdx = i })
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            FeeLine(service.fees[typeIdx.coerceIn(service.fees.indices)], service.feesReadAt ?: service.checkedAt, service.sourceDate)
                        } else {
                            service.fees.forEach { fee -> FeeLine(fee, service.feesReadAt ?: service.checkedAt, service.sourceDate) }
                        }
                        // Item 13 (2026-12-09): the fees stay, the source pointer moves to «مصادر المعلومات».
                        // Instinct 2026-12-09, answer 4: the DATES now show under each fee line above — the
                        // source date plus our reading date — while the source itself stays in «مصادر المعلومات».
                        Text("الرسوم المعروضة استرشادية؛ تفاصيل المصدر في صفحة «مصادر المعلومات» في حسابي.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .65f), lineHeight = 19.sp)
                    }
                }
            }
            if (casePicked && (variant?.note?.isNotBlank() == true || service.note.isNotBlank())) item {
                SectionTitle("ملاحظات مهمة")
                RfCard {
                    if (variant?.note?.isNotBlank() == true) Text(variant.note, fontSize = 12.sp, lineHeight = 20.sp)
                    if (service.note.isNotBlank()) {
                        if (variant?.note?.isNotBlank() == true) Spacer(Modifier.height(8.dp))
                        Text(service.note, fontSize = 12.sp, lineHeight = 20.sp)
                    }
                }
            }
            item {
                // Item 13 (2026-12-09): no source card on this screen — sources live only in
                // «مصادر المعلومات» in «حسابي».
                RfCard {
                    Text("المصدر ووقت التحديث", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("مصادر الخدمة دي ووقت تحديثها في صفحة «مصادر المعلومات» في حسابي.", fontSize = 12.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(8.dp))
                    RfButton("افتح مصادر المعلومات", onClick = { nav.open("profile", "sources") })
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

/** ISO yyyy-MM-dd to dd/MM/yyyy; anything else is shown as-is, never re-guessed. */
private fun dmy(iso: String): String {
    val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").matchEntire(iso.trim())
    return if (m != null) "${m.groupValues[3]}/${m.groupValues[2]}/${m.groupValues[1]}" else iso
}

@Composable
private fun FeeLine(fee: ServiceFee, readAt: String?, serviceSourceDate: String?) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(fee.label, modifier = Modifier.weight(1f), fontSize = 12.sp, lineHeight = 18.sp)
            Spacer(Modifier.width(8.dp))
            if (fee.price != null) Text(fee.price, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.brand)
        }
        when (fee.state) {
            "undated" -> Text("صفحة بلا تاريخ", fontSize = 12.sp, color = if (dark) Color(0xFFFFD28A) else Color(0xFF8A5A00))
            // Item 13 (2026-12-09): the fee state stays, the source name does not.
            "unconfirmed" -> Text("القيمة مش منشورة في صفحة المصدر", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .62f))
            "not_published" -> Text("السعر مش منشور في صفحة المصدر", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .62f))
            "missing" -> Text("صفحة المصدر مش بتعرض قيمة للبند ده", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .62f))
        }
        // Instinct 2026-12-09, answer 4: the SOURCE date under the price, plus our reading date.
        // No date is ever guessed: a source that states no date renders «غير مذكور», and a missing
        // reading date renders the same. The per-fee date wins; the service-level date is the fallback.
        // The «undated» amber tag above stays — it is a real warning.
        Text(
            "تاريخ المصدر: ${(fee.sourceDate ?: serviceSourceDate)?.takeIf { it.isNotBlank() }?.let { dmy(it) } ?: "غير مذكور"} · اتقرا يوم ${readAt?.takeIf { it.isNotBlank() }?.let { dmy(it) } ?: "غير مذكور"}",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .62f)
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .45f))
    }
}
