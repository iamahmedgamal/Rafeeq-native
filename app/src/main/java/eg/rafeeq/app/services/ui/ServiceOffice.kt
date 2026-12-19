package eg.rafeeq.app.services.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
@Composable
fun ServiceOfficeSection(services: AppServices, serviceId: String, serviceName: String) {
    val context = LocalContext.current
    val p = LocalRafeeq.current
    val kind = remember(serviceId, serviceName) { Offices.kindFor(serviceId, serviceName) } ?: return
    val offices = remember(kind) { Offices.of(context, kind) }
    if (offices.isEmpty()) return
    var nearest by remember(kind) { mutableStateOf<Pair<Offices.Office, Double>?>(null) }
    var failure by remember(kind) { mutableStateOf<String?>(null) }
    var openList by remember(kind) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Spacer(Modifier.height(RafeeqSpacing.sm))
    Text(TransitServicesChrome.tr("المكاتب"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brand)
    if (kind.located) {
        RfButton(
            TransitServicesChrome.tr("أقرب مكتب"),
            onClick = {
                scope.launch {
                    if (!services.location.permitted && !services.location.requestPermission()) {
                        failure = TransitServicesChrome.tr("محتاج إذن الموقع عشان أحسب الأقرب. تقدر تشوف القايمة كلها.")
                        return@launch
                    }
                    val fix = services.location.current()
                    if (fix == null) {
                        failure = TransitServicesChrome.tr("مقدرتش أحدد موقعك دلوقتي. القايمة كلها تحت.")
                        return@launch
                    }
                    nearest = Offices.nearest(offices, fix.lat, fix.lng)
                    failure = if (nearest == null) TransitServicesChrome.tr("مفيش مكتب بإحداثي رسمي في القايمة.") else null
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = FusionTokens.actionHeight),
        )
    }
    failure?.let {
        Text(it, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
    }
    nearest?.let { (office, km) ->
        Column(Modifier.fillMaxWidth().padding(top = RafeeqSpacing.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(office.name, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                TransitServicesChrome.tr("على بعد {km} كم", mapOf("km" to String.format(java.util.Locale.US, "%.1f", km))),
                fontSize = RafeeqType.caption, color = p.mutedText,
            )
            if (office.address.isNotBlank()) Text(office.address, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
            RfButtonSecondary(
                TransitServicesChrome.tr("افتح في الخرائط"),
                onClick = { services.urlOpener.open("https://www.google.com/maps/search/?api=1&query=" + office.lat + "," + office.lon) },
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
        val shown = remember(kind, openList) { offices.take(40) }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            for (office in shown) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(office.name, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (office.governorate.isNotBlank()) Text(office.governorate, fontSize = RafeeqType.caption, color = p.mutedText)
                    }
                    if (office.address.isNotBlank()) Text(office.address, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                    // Search by name, never by a coordinate the data does not have.
                    val maps = if (office.hasCoordinate) "https://www.google.com/maps/search/?api=1&query=" + office.lat + "," + office.lon
                    else "https://www.google.com/maps/search/?api=1&query=" + android.net.Uri.encode(office.name + " " + office.governorate)
                    Text(
                        TransitServicesChrome.tr("افتح في الخرائط"),
                        fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brand,
                        modifier = Modifier.heightIn(min = 44.dp).clickable { services.urlOpener.open(maps) },
                    )
                }
            }
            if (offices.size > shown.size) Text(
                TransitServicesChrome.tr("أول {count} مكتب من {total}", mapOf("count" to shown.size, "total" to offices.size)),
                fontSize = RafeeqType.caption, color = p.mutedText,
            )
        }
    }
}
