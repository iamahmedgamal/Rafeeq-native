package eg.rafeeq.app.lanes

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

        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MutedText("العملات والسفر", size = 12)
                Text("سفر وفلوس", fontSize = 24.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) palette.paper else palette.ink)
                MutedText("أسعار العملات، وتجهيز ورقك قبل السفر.", size = 12)
            }

            // The home dollar strip lands here («سفر وفلوس»), so the rates
            // themselves are the first thing on the screen — tapping the
            // dollar used to open only the visa-prep form (sweep tile).
            FxRatesCard(services)

            SectionTitle("رايح فين؟")
            OutlinedTextField(value = destination, onValueChange = { destination = it.take(60); attempted = false; showSummary = false },
                modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("اسم البلد") }, placeholder = { Text("مثال: ألمانيا") })
            if (attempted) TravelPrep.destinationError(destination)?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }

            SectionTitle("غرض السفر")
            RfCard {
                TravelPrep.Purpose.entries.forEachIndexed { index, item ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = purpose == item, onClick = { purpose = item })
                        Text(item.label, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 20.sp)
                    }
                    if (index != TravelPrep.Purpose.entries.lastIndex) Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = .25f))
                }
            }

            RfCard {
                Text("موقف التأشيرة", fontWeight = FontWeight.Bold, color = if (dark) palette.paper else palette.ink)
                Spacer(Modifier.height(6.dp))
                Text(TravelPrep.statusLabel(destination), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.brand)
                MutedText("مش هنعرض إن البلد من غير تأشيرة أو إن التأشيرة عند الوصول إلا لما تكون عندنا شروط موثقة ومحدثة لنفس الجنسية والغرض.", size = 11)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("قائمة تجهز بيها السفر")
                Spacer(Modifier.weight(1f))
                Text("$done / ${TravelPrep.checklist.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            TravelPrep.checklist.forEach { item ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Checkbox(checked = checked[item.id] == true, onCheckedChange = { checked[item.id] = it })
                    Column(Modifier.weight(1f).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(item.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        MutedText(item.note, size = 11)
                    }
                }
            }
            RfCard {
                Text("قبل ما تدفع", fontWeight = FontWeight.Bold)
                MutedText("اتواصل مع سفارة أو قنصلية بلد الوجهة، وراجع شركة الطيران. شروط التأشيرة ممكن تتغير، ومش موجود في النسخة دي جدول موثق لكل الدول.", size = 11)
                MutedText("الجنسية المفترضة في الإرشاد: مصرية. لو جنسيتك مختلفة، لازم تتأكد من الشروط الخاصة بجواز سفرك.", size = 11)
            }
            androidx.compose.material3.Button(onClick = {
                attempted = true
                showSummary = TravelPrep.destinationError(destination) == null
            }, modifier = Modifier.fillMaxWidth()) {
                Text("جهّز مراجعة السفر")
            }
            if (showSummary) {
                RfCard {
                    Text("مراجعة سفرك إلى ${TravelPrep.cleanDestination(destination)}", fontWeight = FontWeight.Bold)
                    MutedText("الغرض: ${purpose.label}", size = 12)
                    MutedText("الجنسية: مصرية — راجع شروط التأشيرة والإقامة حسب الغرض ومدة السفر من سفارة بلد الوجهة قبل الحجز.", size = 11)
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
            cache = object : eg.rafeeq.app.fx.FxCache {
                override fun read() = services.store.get("rafeeq_fx_cache_v4_geneh")?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
                override fun write(snapshotWithTs: org.json.JSONObject) { services.store.set("rafeeq_fx_cache_v4_geneh", snapshotWithTs.toString()) }
            },
            backend = object : eg.rafeeq.app.fx.FxBackend {
                override suspend fun token() = services.auth.idToken()
                override suspend fun get(token: String?) = services.http.getJson("/api/ip?action=exchange_rates_geneh_v1", if (token.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $token"))
            }
        )
        loaded = true
    }
    val labels = mapOf(
        "USD" to "الدولار الأمريكي", "EUR" to "اليورو", "SAR" to "الريال السعودي",
        "AED" to "الدرهم الإماراتي", "GBP" to "الجنيه الإسترليني", "KWD" to "الدينار الكويتي",
    )
    SectionTitle("أسعار العملات")
    RfCard {
        val rates = result?.snapshot?.optJSONObject("rates")
        when {
            rates == null && !loaded -> MutedText("بنجيب الأسعار…", size = 12)
            rates == null -> MutedText("الأسعار مش متاحة دلوقتي. جرّب تاني بعد شوية.", size = 12)
            else -> {
                eg.rafeeq.app.fx.ExchangeRates.CODES.forEachIndexed { index, code ->
                    val rate = rates.optDouble(code).takeIf { it > 0 }
                    if (rate != null) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(labels[code] ?: code, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = if (dark) palette.paper else palette.ink)
                            // The equation is LTR («1 USD = 54.40 جنيه»);
                            // in the RTL row it rendered backwards
                            // («جنيه USD = 54.40 1», sweep #26), so isolate
                            // it the same way the trains times are isolated.
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    "1 $code = " + String.format(java.util.Locale.US, "%.2f", rate) + " جنيه",
                                    fontSize = 13.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, color = palette.brand,
                                )
                            }
                        }
                        if (index != eg.rafeeq.app.fx.ExchangeRates.CODES.lastIndex) Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = .25f))
                    }
                }
                if (result?.stale == true) MutedText("دي آخر أسعار وصلتنا، ممكن تكون اتغيرت.", size = 11)
                val usd = result?.usd
                if (usd != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' }.take(12) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("المبلغ بالدولار") },
                    )
                    amount.toDoubleOrNull()?.takeIf { it > 0 }?.let { value ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            String.format(java.util.Locale.US, "%.2f", value) + " دولار = " +
                                String.format(java.util.Locale.US, "%.2f", value * usd) + " جنيه",
                            fontSize = 14.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold,
                            color = if (dark) palette.paper else palette.ink,
                        )
                    }
                }
            }
        }
    }
}
