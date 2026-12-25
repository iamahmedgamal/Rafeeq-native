package eg.rafeeq.app.services.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.services.Offices
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.mutedText

/**
 * The office part of a service page, drawn only where the app can answer (main, 19 Dec).
 *
 * Traffic and insurance offices carry an official coordinate, so the button computes the nearest one for real and
 * says how far it is. Passport and tax offices carry a written address and no coordinate, so there is no «أقرب مكتب»
 * button to press and get nothing — the list is the answer, with «افتح في الخرائط» searching the office by name.
 * A service whose office list the app does not hold (civil registry, notary, civil status) shows no section at all:
 * those are a documented gap, and a section that cannot be filled is worse than no section.
 */
private const val LIST_PAGE = 50

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ServiceOfficeSection(services: AppServices, serviceId: String, serviceName: String) {
    val context = LocalContext.current
    val p = LocalRafeeq.current
    val kind = remember(serviceId, serviceName) { Offices.kindFor(serviceId, serviceName) } ?: return
    val offices = remember(kind) { Offices.of(context, kind) }
    var nearest by remember(kind) { mutableStateOf<Pair<Offices.Office, Double>?>(null) }
    var failure by remember(kind) { mutableStateOf<String?>(null) }
    var locating by remember(kind) { mutableStateOf(false) }
    var openList by remember(kind) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Spacer(Modifier.height(RafeeqSpacing.sm))
    Text(TransitServicesChrome.tr("المكاتب"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
    if (offices.isEmpty()) {
        // The kind is known and the list is not (Ahmed, 19 Dec): say it plainly. A hidden block reads as «there are
        // no offices», and a nearest button over an empty list would open a directory with nothing of this kind.
        Text(
            TransitServicesChrome.tr("مكاتب {kind} مش مسجّلة عندنا لسه.", mapOf("kind" to kind.labelAr)),
            fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText,
        )
        return
    }
    if (offices.any { it.hasCoordinate }) {
        RfButton(
            text = if (locating) TransitServicesChrome.tr("جارٍ التحديد...") else TransitServicesChrome.tr("أقرب مكتب"),
            enabled = !locating,
            onClick = {
                locating = true
                nearest = null
                failure = null
                scope.launch {
                    try {
                        if (!services.location.permitted && !services.location.requestPermission()) {
                            failure = TransitServicesChrome.tr("محتاج إذن الموقع عشان أحسب الأقرب. تقدر تشوف القايمة كلها.")
                            return@launch
                        }
                        val fix = services.location.current()
                        if (fix == null || !eg.rafeeq.app.offices.OfficeFixQuality.acceptable(
                                fix.lat, fix.lng, fix.accuracyM, fix.timeMs, System.currentTimeMillis(),
                            )) {
                            failure = TransitServicesChrome.tr("محتاج موقع حديث ودقيق عشان نحدد الأقرب. القايمة لسه متاحة.")
                            return@launch
                        }
                        nearest = Offices.nearest(offices, fix.lat, fix.lng)
                        failure = if (nearest == null) TransitServicesChrome.tr("مفيش مكتب بإحداثي رسمي في القايمة.") else null
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failure = TransitServicesChrome.tr("مقدرتش أحدد موقعك دلوقتي. القايمة كلها تحت.")
                    } finally {
                        locating = false
                    }
                }
            },
            // The pill floats over this page and this button never scrolls away from it, so the call to action
            // ends before the pill instead of under it (main, 23 Dec: it covered the primary action outright).
            modifier = Modifier.fillMaxWidth()
                .absolutePadding(right = eg.rafeeq.app.ui.EdgeClearance.FAB_END_RESERVE_DP.dp)
                .heightIn(min = FusionTokens.actionHeight),
        )
    }
    failure?.let {
        Text(it, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
    }
    nearest?.let { (office, km) ->
        Column(Modifier.fillMaxWidth().padding(top = RafeeqSpacing.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(office.name, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                TransitServicesChrome.tr("مسافة خط مستقيم تقريبية: {km} كم", mapOf("km" to String.format(java.util.Locale.US, "%.1f", km))),
                fontSize = RafeeqType.caption, color = p.mutedText,
            )
            if (office.address.isNotBlank()) Text(office.address, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
            RfButtonSecondary(
                TransitServicesChrome.tr("ابدأ المسار"),
                onClick = { office.directionsUrl()?.let(services.urlOpener::open) },
                modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight),
            )
        }
    }
    // The list is the whole answer for the kinds without coordinates, and a second way in for the ones with them.
    val label = if (openList) TransitServicesChrome.tr("اقفل قايمة المكاتب") else TransitServicesChrome.tr("قايمة المكاتب ({count})", mapOf("count" to offices.size))
    RfButtonSecondary(
        label,
        onClick = { openList = !openList },
        modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight),
    )
    if (openList) {
        // A governorate filter instead of a hard 40-row cut (review, 19 Dec): tax has 323 offices and insurance 572,
        // and someone in Alexandria would never have seen theirs. The picker starts on every governorate the kind
        // actually has, and the list shows all of that governorate's offices.
        val governorates = remember(kind) { offices.map { it.governorate }.filter { it.isNotBlank() }.distinct() }
        // The default is the governorate the app already believes the person is in — the city their prayers are
        // worked out for, which is the only place the app stores it. When that city is not one of this kind's
        // governorates (or nothing was ever picked), the filter starts on «كل المحافظات», never on a guess.
        val homeGov = remember(kind) {
            runCatching {
                eg.rafeeq.app.worship.ui.WorshipCache.cityPreference(eg.rafeeq.app.lanes.KvWorship(services.store))
            }.getOrDefault("")
        }
        var pickedGov by remember(kind) {
            mutableStateOf(
                governorates.firstOrNull { it == homeGov }
                    ?: governorates.firstOrNull { eg.rafeeq.app.services.ServiceCategory.norm(it) == eg.rafeeq.app.services.ServiceCategory.norm(homeGov) }
            )
        }
        // Fifty rows a page, not five hundred and seventy-two in one column: the page is drawn whole, so «كل
        // المحافظات» for insurance was 572 rows built at once. The count says what is left, so nothing disappears
        // without a number.
        var shownCount by remember(kind, pickedGov) { mutableStateOf(LIST_PAGE) }
        if (governorates.size > 1) {
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                eg.rafeeq.app.ui.kit.RfChip(TransitServicesChrome.tr("كل المحافظات"), selected = pickedGov == null, onClick = { pickedGov = null })
                for (gov in governorates) {
                    eg.rafeeq.app.ui.kit.RfChip(gov, selected = pickedGov == gov, onClick = { pickedGov = if (pickedGov == gov) null else gov })
                }
            }
        }
        val inGov = remember(kind, offices, pickedGov) {
            if (pickedGov == null) offices else offices.filter { it.governorate == pickedGov }
        }
        val shown = remember(inGov, shownCount) { inGov.take(shownCount) }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            for (office in shown) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(office.name, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (office.governorate.isNotBlank()) Text(office.governorate, fontSize = RafeeqType.caption, color = p.mutedText)
                    }
                    if (office.address.isNotBlank()) Text(office.address, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                    val maps = office.directionsUrl()
                    if (maps != null) {
                        RfButtonSecondary(TransitServicesChrome.tr("ابدأ المسار"), onClick = { services.urlOpener.open(maps) })
                    } else {
                        Text(TransitServicesChrome.tr("مفيش إحداثيات موثّقة للمكتب ده. راجع العنوان قبل ما تروح."),
                            fontSize = RafeeqType.caption, color = p.mutedText)
                    }
                }
            }
            if (shown.size < inGov.size) {
                RfButtonSecondary(
                    TransitServicesChrome.tr("شوف الباقي ({count})", mapOf("count" to (inGov.size - shown.size))),
                    onClick = { shownCount += LIST_PAGE },
                    modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight),
                )
            }
            Text(
                TransitServicesChrome.tr("{count} مكتب", mapOf("count" to inGov.size)),
                fontSize = RafeeqType.caption, color = p.mutedText,
            )
        }
    }
}
