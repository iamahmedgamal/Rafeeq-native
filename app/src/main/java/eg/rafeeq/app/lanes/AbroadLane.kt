package eg.rafeeq.app.lanes

import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.i18n.ProTravelChrome

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.abroad.TravelPrep
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/** Lane G — travel preparation. Visa eligibility is never guessed without a verified country ruleset. */
object AbroadLane : LaneEntry {
    override val tabId = "abroad"

    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        var destination by remember { mutableStateOf("") }
        var purpose by remember { mutableStateOf(TravelPrep.Purpose.TOURISM) }
        var attempted by remember { mutableStateOf(false) }
        var showSummary by remember { mutableStateOf(false) }
        val checked = remember { mutableStateMapOf<String, Boolean>() }
        val dark = LocalIsDark.current
        val palette = LocalRafeeq.current
        val done = TravelPrep.checklist.count { checked[it.id] == true }

        // The floating R sat on the amount field and the result line (21 Dec): the column ended with 12dp
        // and no clearance, so the same EdgeClearance formula the home screen uses now ends it.
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(
                    top = 12.dp,
                    bottom = eg.rafeeq.app.ui.EdgeClearance.contentBottomClearanceDp(0f, 16f).dp,
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MutedText(ProTravelChrome.tr("العملات والسفر"), size = 12)
                Text(ProTravelChrome.tr("سفر وفلوس"), fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.Bold, color = if (dark) palette.paper else palette.ink)
                MutedText(ProTravelChrome.tr("أسعار العملات، وتجهيز ورقك قبل السفر."), size = 12)
            }

            // The home dollar strip lands here («سفر وفلوس»), so the rates
            // themselves are the first thing on the screen — tapping the
            // dollar used to open only the visa-prep form (sweep tile).
            FxRatesCard(services)

            // The documented table the card was waiting for (19 Dec): what each country's money is called, and the
            // day the table was read. A currency with no published symbol shows its name instead.
            val countries = eg.rafeeq.app.abroad.Countries.all(androidx.compose.ui.platform.LocalContext.current)
            if (countries.isNotEmpty()) {
                SectionTitle(ProTravelChrome.tr("الدول وعملاتها"))
                RfCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        countries.forEach { row ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(row.nameAr, Modifier.weight(1f), fontSize = RafeeqType.label, lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold, color = if (dark) palette.paper else palette.ink)
                                Text(row.money, fontSize = RafeeqType.label, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (dark) palette.mint else palette.brand)
                                Spacer(Modifier.width(8.dp))
                                Text(row.currencyCode, fontSize = RafeeqType.caption, lineHeight = 18.sp, color = palette.muted)
                            }
                        }
                    }
                }
            }

            SectionTitle(ProTravelChrome.tr("رايح فين؟"))
            OutlinedTextField(value = destination, onValueChange = { destination = it.take(60); attempted = false; showSummary = false },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(ProTravelChrome.tr("اسم البلد")) }, placeholder = { Text(ProTravelChrome.tr("مثال: ألمانيا")) })
            if (attempted) TravelPrep.destinationError(destination)?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = RafeeqType.caption) }

            SectionTitle(ProTravelChrome.tr("غرض السفر"))
            RfCard {
                TravelPrep.Purpose.entries.forEachIndexed { index, item ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = purpose == item, onClick = { purpose = item })
                        Text(ProTravelChrome.tr(item.label), Modifier.weight(1f), fontSize = RafeeqType.label, lineHeight = 20.sp)
                    }
                    if (index != TravelPrep.Purpose.entries.lastIndex) Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = .25f))
                }
            }

            RfCard {
                Text(ProTravelChrome.tr("موقف التأشيرة"), fontWeight = FontWeight.Bold, color = if (dark) palette.paper else palette.ink)
                Spacer(Modifier.height(8.dp))
                Text(TravelPrep.statusLabel(destination), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = palette.brand)
                MutedText(ProTravelChrome.tr("مش هنعرض إن البلد من غير تأشيرة أو إن التأشيرة عند الوصول إلا لما تكون عندنا شروط موثقة ومحدثة لنفس الجنسية والغرض."), size = 12)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(ProTravelChrome.tr("قائمة تجهز بيها السفر"))
                Spacer(Modifier.weight(1f))
                Text("$done / ${TravelPrep.checklist.size}", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
            }
            TravelPrep.checklist.forEach { item ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Checkbox(checked = checked[item.id] == true, onCheckedChange = { checked[item.id] = it })
                    Column(Modifier.weight(1f).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(ProTravelChrome.tr(item.title), fontSize = RafeeqType.label, fontWeight = FontWeight.SemiBold)
                        MutedText(ProTravelChrome.tr(item.note), size = 12)
                    }
                }
            }
            RfCard {
                Text(ProTravelChrome.tr("قبل ما تدفع"), fontWeight = FontWeight.Bold)
                MutedText(ProTravelChrome.tr("اتواصل مع سفارة أو قنصلية بلد الوجهة، وراجع شركة الطيران. شروط التأشيرة ممكن تتغير، ومش موجود في النسخة دي جدول موثق لكل الدول."), size = 12)
                MutedText(ProTravelChrome.tr("الجنسية المفترضة في الإرشاد: مصرية. لو جنسيتك مختلفة، لازم تتأكد من الشروط الخاصة بجواز سفرك."), size = 12)
            }
            RfButton(
                text = ProTravelChrome.tr("جهّز مراجعة السفر"),
                onClick = {
                    attempted = true
                    showSummary = TravelPrep.destinationError(destination) == null
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (showSummary) {
                RfCard {
                    Text(ProTravelChrome.tr("مراجعة سفرك إلى {destination}", mapOf("destination" to TravelPrep.cleanDestination(destination))), fontWeight = FontWeight.Bold)
                    MutedText(ProTravelChrome.tr("الغرض: {purpose}", mapOf("purpose" to ProTravelChrome.tr(purpose.label))), size = 12)
                    MutedText(ProTravelChrome.tr("الجنسية: مصرية — راجع شروط التأشيرة والإقامة حسب الغرض ومدة السفر من سفارة بلد الوجهة قبل الحجز."), size = 12)
                }
            }
            Spacer(Modifier.height(96.dp)) // clear of the floating R button
        }
    }
}

/**
 * Live currency rates from the same source and cache as the home dollar
 * strip (FxLoader over geneh, guest-readable), so the number a person
 * tapped on Home is the number this screen opens with. A stale snapshot
 * is labelled stale; no snapshot at all says so instead of inventing one.
 */
@Composable
private fun FxRatesCard(services: AppServices) {
    val dark = LocalIsDark.current
    val palette = LocalRafeeq.current
    var result by remember { mutableStateOf<eg.rafeeq.app.fx.FxResult?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("100") }
    LaunchedEffect(Unit) {
        result = eg.rafeeq.app.fx.FxLoader.load(System.currentTimeMillis(),
            cache = eg.rafeeq.app.fx.FxWiring.cache(services.store),
            backend = eg.rafeeq.app.fx.FxWiring.backend(services.http, services.auth)
        )
        loaded = true
    }
    val labels = mapOf(
        "USD" to ProTravelChrome.tr("الدولار الأمريكي"), "EUR" to ProTravelChrome.tr("اليورو"), "SAR" to ProTravelChrome.tr("الريال السعودي"),
        "AED" to ProTravelChrome.tr("الدرهم الإماراتي"), "GBP" to ProTravelChrome.tr("الجنيه الإسترليني"), "KWD" to ProTravelChrome.tr("الدينار الكويتي"),
    )
    SectionTitle(ProTravelChrome.tr("أسعار العملات"))
    RfCard {
        val rates = result?.snapshot?.optJSONObject("rates")
        when {
            rates == null && !loaded -> MutedText(ProTravelChrome.tr("بنجيب الأسعار…"), size = 12)
            rates == null -> MutedText(ProTravelChrome.tr("الأسعار مش متاحة دلوقتي. جرّب تاني بعد شوية."), size = 12)
            else -> {
                eg.rafeeq.app.fx.ExchangeRates.CODES.forEachIndexed { index, code ->
                    val rate = rates.optDouble(code).takeIf { it > 0 }
                    if (rate != null) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(labels[code]?.let { ProTravelChrome.tr(it) } ?: code, Modifier.weight(1f), fontSize = RafeeqType.label, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = if (dark) palette.paper else palette.ink)
                            // The equation is LTR («1 USD = 54.40 جنيه»);
                            // in the RTL row it rendered backwards
                            // («جنيه USD = 54.40 1», sweep #26), so isolate
                            // it the same way the trains times are isolated.
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    "1 $code = " + String.format(java.util.Locale.US, "%.2f", rate) + " " + ProTravelChrome.tr("جنيه"),
                                    fontSize = RafeeqType.label, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = palette.brand,
                                )
                            }
                        }
                        if (index != eg.rafeeq.app.fx.ExchangeRates.CODES.lastIndex) Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = .25f))
                    }
                }
                if (result?.stale == true) MutedText(ProTravelChrome.tr("دي آخر أسعار وصلتنا، ممكن تكون اتغيرت."), size = 12)
                // Converter for every listed currency, both directions, on the
                // rounded rate the rows print (web parity). It was USD-only,
                // one direction, and multiplied the raw four-decimal rate.
                var convCode by remember { mutableStateOf("USD") }
                var egpToForeign by remember { mutableStateOf(false) }
                val convRate = eg.rafeeq.app.fx.ExchangeDisplay.rateValue(rates.optDouble(convCode).takeIf { it > 0 })
                if (convRate != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        eg.rafeeq.app.fx.ExchangeRates.CODES.forEach { code ->
                            androidx.compose.material3.FilterChip(
                                selected = convCode == code,
                                onClick = { convCode = code },
                                label = { Text(code, fontSize = RafeeqType.caption) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { input ->
                            val cleaned = input.filter { c -> c.isDigit() || c == '.' }
                            val firstDot = cleaned.indexOf('.')
                            amount = (if (firstDot < 0) cleaned else cleaned.substring(0, firstDot + 1) + cleaned.substring(firstDot + 1).replace(".", "")).take(12)
                        },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(if (egpToForeign) ProTravelChrome.tr("المبلغ بالجنيه") else ProTravelChrome.tr("المبلغ بـ{currency}", mapOf("currency" to (labels[convCode]?.let { ProTravelChrome.tr(it) } ?: convCode)))) },
                    )
                    RfTextAction(
                        text = if (egpToForeign) ProTravelChrome.tr("حوّل من {currency} للجنيه", mapOf("currency" to (labels[convCode]?.let { ProTravelChrome.tr(it) } ?: convCode))) else ProTravelChrome.tr("حوّل من الجنيه لـ{currency}", mapOf("currency" to (labels[convCode]?.let { ProTravelChrome.tr(it) } ?: convCode))),
                        onClick = { egpToForeign = !egpToForeign },
                    )
                    amount.toDoubleOrNull()?.takeIf { it > 0 }?.let { value ->
                        val converted = if (egpToForeign) value / convRate else value * convRate
                        Text(
                            String.format(java.util.Locale.US, "%,.2f", value) + (if (egpToForeign) " " + ProTravelChrome.tr("جنيه") + " = " else " " + (labels[convCode]?.let { ProTravelChrome.tr(it) } ?: convCode) + " = ") +
                                String.format(java.util.Locale.US, "%,.2f", converted) + (if (egpToForeign) " " + (labels[convCode]?.let { ProTravelChrome.tr(it) } ?: convCode) else " " + ProTravelChrome.tr("جنيه")),
                            fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold,
                            color = if (dark) palette.paper else palette.ink,
                        )
                    }
                }
            }
        }
    }
}
