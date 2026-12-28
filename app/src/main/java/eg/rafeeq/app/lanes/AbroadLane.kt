package eg.rafeeq.app.lanes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.i18n.HomeProfileChrome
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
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
import eg.rafeeq.app.ui.theme.RafeeqRadius
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.selectedFill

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
                    // The column reserves the pill's own band (main, 28 Dec 2026). It used to end at 0dp because
                    // «AppHost reserves the FAB band once for every screen» - true until 23 Dec, when the shell
                    // stopped reserving anything and the clearance moved into each scroller. This lane never got
                    // its half back: with 0dp the column ends under the floating R, so the last card can never be
                    // scrolled clear of it.
                    bottom = eg.rafeeq.app.ui.kit.floatingContentBottomPadding(),
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(ProTravelChrome.tr("سفر وفلوس"), fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.Bold, color = if (dark) palette.paper else palette.ink)

            // The home dollar strip lands here («سفر وفلوس»), so the rates
            // themselves are the first thing on the screen — tapping the
            // dollar used to open only the visa-prep form (sweep tile).
            var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                eg.rafeeq.app.ui.kit.RfChip(ProTravelChrome.tr("ذهب وعملات"), selected = section == 0, modifier = Modifier.weight(1f), onClick = { section = 0 })
                eg.rafeeq.app.ui.kit.RfChip(ProTravelChrome.tr("السفر"), selected = section == 1, modifier = Modifier.weight(1f), onClick = { section = 1 })
            }
            if (section == 0) { FxRatesCard(services); GoldCard(services) } else {

            SectionTitle(ProTravelChrome.tr("رايح فين؟"))
            OutlinedTextField(value = destination, onValueChange = { destination = it.take(60); attempted = false; showSummary = false },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(ProTravelChrome.tr("اسم البلد")) }, placeholder = { Text(ProTravelChrome.tr("مثال: ألمانيا")) }, colors = eg.rafeeq.app.ui.kit.rfFieldColors())
            if (attempted) TravelPrep.destinationError(destination)?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = RafeeqType.caption) }

            SectionTitle(ProTravelChrome.tr("غرض السفر"))
            RfCard {
                TravelPrep.Purpose.entries.forEachIndexed { index, item ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = purpose == item, role = Role.RadioButton) { purpose = item },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = purpose == item, onClick = null, colors = eg.rafeeq.app.ui.kit.rfRadioColors())
                        Text(ProTravelChrome.tr(item.label), Modifier.weight(1f), fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label))
                    }
                    // Inset past the radio (48dp) to the label's own edge.
                    if (index != TravelPrep.Purpose.entries.lastIndex) Divider(Modifier.padding(start = 48.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = .25f))
                }
            }

            RfCard {
                Text(ProTravelChrome.tr("موقف التأشيرة"), fontWeight = FontWeight.Bold, color = if (dark) palette.paper else palette.ink)
                Spacer(Modifier.height(8.dp))
                Text(TravelPrep.statusLabel(destination), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = palette.brandText)
                MutedText(ProTravelChrome.tr("مش هنعرض إن البلد من غير تأشيرة أو إن التأشيرة عند الوصول إلا لما تكون عندنا شروط موثقة ومحدثة لنفس الجنسية والغرض."), size = 12)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(ProTravelChrome.tr("قائمة تجهز بيها السفر"))
                Spacer(Modifier.weight(1f))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Text("$done / ${TravelPrep.checklist.size}", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold) }
            }
            TravelPrep.checklist.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(value = checked[item.id] == true, role = Role.Checkbox) { checked[item.id] = it }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    eg.rafeeq.app.ui.kit.RfCheckbox(checked = checked[item.id] == true, onCheckedChange = null)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
            }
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
                // One selector, not two: the rate rows are the converter's
                // currency choice (tap a row), so the separate code-chip row
                // that repeated the same six currencies is gone (lane C).
                var convCode by remember { mutableStateOf("USD") }
                val presentCodes = eg.rafeeq.app.fx.ExchangeRates.CODES.filter { (rates.optDouble(it).takeIf { r -> r > 0 }) != null }
                presentCodes.forEachIndexed { index, code ->
                    val rate = rates.optDouble(code).takeIf { it > 0 }
                    if (rate != null) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .then(if (convCode == code) Modifier.background(palette.selectedFill, androidx.compose.foundation.shape.RoundedCornerShape(RafeeqRadius.control)) else Modifier)
                                .semantics { selected = convCode == code }
                                .clickable(role = Role.RadioButton) { convCode = code }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(labels[code]?.let { ProTravelChrome.tr(it) } ?: code, Modifier.weight(1f), fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.Bold, color = if (dark) palette.paper else palette.ink)
                            // The equation is LTR («1 USD = 54.40 جنيه»);
                            // in the RTL row it rendered backwards
                            // («جنيه USD = 54.40 1», sweep #26), so isolate
                            // it the same way the trains times are isolated.
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    "1 $code = " + String.format(java.util.Locale.US, "%.2f", rate) + " " + ProTravelChrome.tr("جنيه"),
                                    fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.Bold, color = palette.brandText,
                                )
                            }
                        }
                        if (index != presentCodes.lastIndex) Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = .25f))
                    }
                }
                // When the rates were published, beside the rates themselves, with the time as well as the
                // day (a same-day rate from this morning is not this evening's), and the source named on
                // its own small line the way the gold card names Daleelak: the snapshot is only accepted
                // from geneh.app (ExchangeRates.validGeneh), so that is the name printed, never a guess.
                result?.updatedAt?.let { at ->
                    val stamp = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.of("Africa/Cairo"))
                        .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm", java.util.Locale.US))
                    MutedText(HomeProfileChrome.tr("آخر تحديث: {date}", mapOf("date" to stamp)), size = 12)
                }
                if (result?.stale == true) MutedText(ProTravelChrome.tr("دي آخر أسعار وصلتنا، ممكن تكون اتغيرت."), size = 12)
                MutedText(HomeProfileChrome.tr("جنيه، أسعار العملات") + " · geneh.app", size = 12)
                // Converter for every listed currency, both directions, on the
                // rounded rate the rows print (web parity). It was USD-only,
                // one direction, and multiplied the raw four-decimal rate.
                var egpToForeign by remember { mutableStateOf(false) }
                val convRate = eg.rafeeq.app.fx.ExchangeDisplay.rateValue(rates.optDouble(convCode).takeIf { it > 0 })
                if (convRate != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { input ->
                            // Arabic-Indic digits and the Arabic decimal separator are typed on Arabic keyboards;
                            // filtering them out silently ate the amount and the result vanished.
                            val cleaned = input.map { c -> when (c) { in '٠'..'٩' -> '0' + (c - '٠'); '٫', ',' -> '.'; else -> c } }
                                .filter { c -> c in '0'..'9' || c == '.' }.joinToString("")
                            val firstDot = cleaned.indexOf('.')
                            amount = (if (firstDot < 0) cleaned else cleaned.substring(0, firstDot + 1) + cleaned.substring(firstDot + 1).replace(".", "")).take(12)
                        },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        label = { Text(if (egpToForeign) ProTravelChrome.tr("المبلغ بالجنيه") else ProTravelChrome.tr("المبلغ بـ{currency}", mapOf("currency" to (labels[convCode]?.let { ProTravelChrome.tr(it) } ?: convCode)))) },colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                    eg.rafeeq.app.ui.kit.RfButtonSecondary(
                        modifier = Modifier.fillMaxWidth(),
                        text = if (egpToForeign) ProTravelChrome.tr("حوّل من {currency} للجنيه", mapOf("currency" to (labels[convCode]?.let { ProTravelChrome.tr(it) } ?: convCode))) else ProTravelChrome.tr("حوّل من الجنيه لـ{currency}", mapOf("currency" to (labels[convCode]?.let { ProTravelChrome.tr(it) } ?: convCode))),
                        onClick = {
                            // Swapping direction keeps the same money: the converted value becomes the new
                            // amount, instead of the same number silently changing currency.
                            amount.toDoubleOrNull()?.takeIf { it > 0 }?.let { value ->
                                amount = String.format(java.util.Locale.US, "%.2f", if (egpToForeign) value / convRate else value * convRate)
                            }
                            egpToForeign = !egpToForeign
                        },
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

/**
 * Gold prices from Daleelak's public feed (the source the website already reads), under the FX card in the same
 * section. Ahmed's rule: no number without a source. The feed is taken whole or not at all - a stale, aging,
 * non-competitive or internally inconsistent feed draws a plate with no number instead of a doubtful one.
 */
@Composable
private fun GoldCard(services: AppServices) {
    val dark = LocalIsDark.current
    val palette = LocalRafeeq.current
    val uri = LocalUriHandler.current
    var result by remember { mutableStateOf<eg.rafeeq.app.fx.GoldResult?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        result = eg.rafeeq.app.fx.GoldLoader.load(System.currentTimeMillis(),
            cache = eg.rafeeq.app.fx.GoldWiring.cache(services.store),
            backend = eg.rafeeq.app.fx.GoldWiring.backend(services.http)
        )
        loaded = true
    }
    SectionTitle(ProTravelChrome.tr("أسعار الذهب"))
    RfCard {
        val r = result
        when {
            r == null && !loaded -> MutedText(ProTravelChrome.tr("بنجيب أسعار الذهب…"), size = 12)
            r == null -> MutedText(ProTravelChrome.tr("أسعار الذهب مش متاحة دلوقتي. مش بنعرض رقم من غير مصدر موثق."), size = 12)
            else -> {
                val quotes = r.snapshot.quotes
                quotes.forEachIndexed { index, quote ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            ProTravelChrome.tr(quote.label) + if (quote.id == "GOLDPOUND-EGP") "" else " · " + ProTravelChrome.tr("الجرام"),
                            Modifier.weight(1f), fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.Bold,
                            color = if (dark) palette.paper else palette.ink,
                        )
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            PriceLine(ProTravelChrome.tr("بتشتري"), quote.buy, palette.brand)
                            PriceLine(ProTravelChrome.tr("بتبيع"), quote.sell, if (dark) palette.paper else palette.ink)
                        }
                    }
                    if (index != quotes.lastIndex) Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = .25f))
                }
                val day = runCatching {
                    java.time.LocalDate.parse(r.snapshot.asOf).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy", java.util.Locale.US))
                }.getOrDefault(r.snapshot.asOf)
                MutedText(ProTravelChrome.tr("أسعار تجار في مصر، مش السعر العالمي. الأسعار ليوم {day}.", mapOf("day" to day)), size = 12)
                // The feed's own generation time beside its day: a price generated this morning and read
                // tonight, or a cached one after a failed read, must not read as a live quote.
                val stamp = java.time.Instant.ofEpochMilli(r.snapshot.generatedAt).atZone(java.time.ZoneId.of("Africa/Cairo"))
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm", java.util.Locale.US))
                MutedText(HomeProfileChrome.tr("آخر تحديث: {date}", mapOf("date" to stamp)), size = 12)
                if (r.stale) MutedText(ProTravelChrome.tr("دي آخر أسعار وصلتنا، ممكن تكون اتغيرت."), size = 12)
                // Daleelak's licence asks for a visible link to the source next to the prices.
                Text(
                    ProTravelChrome.tr("المصدر: دليلك · getdaleelak.com"),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).clickable(role = Role.Button) { runCatching { uri.openUri("https://getdaleelak.com") } },
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = palette.brandText,
                )
            }
        }
    }
}

/** One side of a gold row: the word, then the amount isolated LTR so an Arabic row never reverses it. */
@Composable
private fun PriceLine(label: String, value: Double, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MutedText(label, size = 12)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                String.format(java.util.Locale.US, "%,.2f", value) + " " + ProTravelChrome.tr("ج.م"),
                fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.Bold, color = color,
            )
        }
    }
}
