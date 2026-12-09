package eg.rafeeq.app.transit.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.transit.DateFormat
import eg.rafeeq.app.transit.bus.BusBoardState
import eg.rafeeq.app.transit.bus.BusOperatorDescriptor
import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusOperatorKind
import eg.rafeeq.app.transit.bus.BusOperators
import eg.rafeeq.app.transit.bus.BusPlace
import eg.rafeeq.app.transit.bus.BusSeatMap
import eg.rafeeq.app.transit.bus.BusSeatMapResult
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.BusTripOrigin
import eg.rafeeq.app.transit.bus.BusViewModel
import eg.rafeeq.app.transit.bus.availability
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.trains.BusAvailability
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Live intercity-bus board, mounted at the top of the intercity tab
 * (see IntercityTab). Old design only: the transit kit pieces
 * (RfCard, TChip, SelectField, …) and the app palette, no identity
 * changes.
 *
 * SOURCES RULE (Ahmed, 2026-12-09): no source name, URL or "last
 * read" line on this screen — provenance lives in Profile >
 * «مصادر المعلومات» ([BusSources]). The only dates on this screen
 * are the price-date lines under SNAPSHOT price cards (Instinct
 * answer 4: source date + our reading date). The "احجز رسميًا"
 * buttons are actions, not citations — same as the trains tab's
 * "الحجز الرسمي" button.
 *
 * What this screen deliberately does NOT do:
 * - No seat map for High Jet / SuperJet / BlueBus: none exists on
 *   the public surface. Only GoBus trips get a "خريطة المقاعد" button.
 * - No live map, no vehicle location: none exists for any operator.
 * - No auto-refresh, no timer: the board loads when the user asks,
 *   the seat map loads when the user taps its trip.
 */

private fun fmtEgp(v: Double): String {
    val f = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.ENGLISH))
    return f.format(v)
}

/** Picker label: Arabic name first, then the operator's own English name / region when it disambiguates. */
private fun placeLabel(place: BusPlace): String {
    var label = place.name
    if (!place.nameEn.isNullOrBlank() && place.nameEn != place.name) label += " (${place.nameEn})"
    if (!place.region.isNullOrBlank()) label += " — ${place.region}"
    return label
}

/** Labels must be unique for SelectField; a duplicate gets the operator's own code appended (never a renamed place). */
private fun uniqueLabels(places: List<BusPlace>): List<Pair<String, BusPlace>> {
    val base = places.map { placeLabel(it) to it }
    val counts = base.groupingBy { it.first }.eachCount()
    return base.map { (label, place) ->
        if ((counts[label] ?: 0) > 1) "${label} (${place.id})" to place else label to place
    }
}

@Composable fun BusBoardScreen(vm: BusViewModel) {
    val operatorId by vm.operatorId.collectAsState()
    val placesState by vm.places.collectAsState()
    val from by vm.from.collectAsState()
    val to by vm.to.collectAsState()
    val date by vm.date.collectAsState()
    val board by vm.board.collectAsState()
    val uri = LocalUriHandler.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Bold("رحلات أتوبيسات مباشرة", 14)
                Muted("جو باص وهاي جيت وسوبر جيت وبلو باص — الرحلات والمقاعد بتتقرا دلوقتي من موقع كل شركة، من غير وسيط. اختر الشركة والخط والتاريخ، وبعدين اعرض الرحلات.")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(vm.operators) { op ->
                        TChip(op.nameAr, operatorId == op.id) { vm.selectOperator(op.id) }
                    }
                }
            }
        }

        val descriptor = BusOperators.byId(operatorId)?.descriptor
        if (descriptor?.kind == BusOperatorKind.HANDOFF) {
            HandoffBusCard(descriptor, descriptor.handoffReasonAr ?: "")
            return@Column
        }

        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (val ps = placesState) {
                    BusViewModel.PlacesState.Idle, BusViewModel.PlacesState.Loading ->
                        Muted("جارٍ تحميل المحطات…")
                    is BusViewModel.PlacesState.Failed -> {
                        Muted(ps.reasonAr)
                        SmallButton("جرّب تاني", { vm.loadPlaces() })
                    }
                    is BusViewModel.PlacesState.Ready -> {
                        val fromPairs = uniqueLabels(vm.fromOptions(ps.places))
                        val toPairs = uniqueLabels(vm.toOptions(ps.places))
                        val fromLabel = from?.let { p -> fromPairs.firstOrNull { it.second.id == p.id }?.first } ?: ""
                        val toLabel = to?.let { p -> toPairs.firstOrNull { it.second.id == p.id }?.first } ?: ""
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectField(
                                fromPairs.map { it.first }, fromLabel,
                                { label -> vm.selectFrom(fromPairs.firstOrNull { it.first == label }?.second) },
                                { if (it.isEmpty()) "من" else it }, Modifier.weight(1f),
                            )
                            SelectField(
                                toPairs.map { it.first }, toLabel,
                                { label -> vm.selectTo(toPairs.firstOrNull { it.first == label }?.second) },
                                { if (it.isEmpty()) "إلى" else it }, Modifier.weight(1f),
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(vm.nextDays()) { day ->
                                TChip(DateFormat.dmy(day.toString()), date == day) { vm.setDate(day) }
                            }
                        }
                        SmallButton(
                            "اعرض الرحلات", { vm.loadBoard() },
                            filled = true, enabled = vm.canSearch(),
                        )
                        if (!vm.canSearch()) Muted("اختار نقطة القيام والوصول (لازم يكونوا مختلفين).")
                    }
                }
            }
        }

        when (val b = board) {
            BusBoardState.Idle -> Unit
            BusBoardState.Loading -> RfCard { Muted("جارٍ قراءة الرحلات…") }
            is BusBoardState.Live -> {
                if (b.trips.isEmpty()) {
                    RfCard {
                        Muted("مفيش رحلات للخط ده في اليوم ده حسب الشركة — ده مش معناه إن الخط موقوف.")
                        SmallButton("احجز من موقع الشركة ↗", { uri.openUri(b.bookUrl) })
                    }
                } else {
                    Muted("الرحلات دي مقروءة دلوقتي من موقع الشركة — المقاعد ممكن تتغير.")
                    b.trips.forEach { trip -> LiveBusTripCard(trip, b.bookUrl, vm) }
                }
            }
            is BusBoardState.Snapshot -> {
                RfCard {
                    Amber(
                        "الموقع ما ردّش، فدي عينة محفوظة مش رحلات حية: أسعار يوم " +
                            DateFormat.dmy(b.travelDate) + " (اتقرت " + DateFormat.dmy(b.fetchedAt) +
                            "). التوافر غير مؤكد، والمواعيد مش مذكورة في العينة.",
                    )
                }
                b.trips.forEach { trip -> LiveBusTripCard(trip, b.bookUrl, vm) }
            }
            is BusBoardState.Handoff -> HandoffBusCard(b.descriptor, b.reasonAr)
            is BusBoardState.Unavailable -> {
                RfCard {
                    Muted(b.reasonAr)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallButton("جرّب تاني", { vm.loadBoard() })
                        if (b.bookUrl.isNotEmpty()) SmallButton("احجز من موقع الشركة ↗", { uri.openUri(b.bookUrl) })
                    }
                }
            }
        }
    }
}

@Composable private fun HandoffBusCard(descriptor: BusOperatorDescriptor, reasonAr: String) {
    val uri = LocalUriHandler.current
    val ctx = LocalContext.current
    RfCard {
        Bold(descriptor.nameAr, 14)
        Muted(reasonAr)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val booking = descriptor.bookingUrl ?: descriptor.siteUrl
            if (!booking.isNullOrEmpty()) SmallButton("افتح موقع الحجز ↗", { uri.openUri(booking) }, filled = true)
            descriptor.dialNumber?.let { number ->
                SmallButton("اتصل بـ $number", {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
                    }
                })
            }
        }
    }
}

@Composable private fun LiveBusTripCard(trip: BusTrip, bookUrl: String, vm: BusViewModel) {
    val uri = LocalUriHandler.current
    val seatMaps by vm.seatMaps.collectAsState()
    val seatBusy by vm.seatMapBusy.collectAsState()
    var seatsOpen by remember(trip.id) { mutableStateOf(false) }
    val isSnapshot = trip.originKind == BusTripOrigin.SNAPSHOT
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (trip.departAt != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Bold(trip.departHhMm() ?: "", 18)
                        Body("←", 14)
                        Bold(trip.arriveHhMm() ?: "؟", 18)
                        if (trip.arrivesNextDay()) Muted("(اليوم التالي)")
                    }
                } else {
                    Bold("الموعد غير مذكور في العينة", 14)
                }
                trip.className?.let { SoftPill(it) }
            }
            Body("${trip.fromName} ← ${trip.toName}", 12, bold = true)
            trip.durationMin?.let { Muted("المدة: $it دقيقة") }
            when {
                isSnapshot && trip.priceNoteAr != null -> Amber(trip.priceNoteAr)
                trip.fareEgp != null -> Bold("السعر: ${fmtEgp(trip.fareEgp)} ج.م", 12)
                else -> Muted("السعر غير مذكور")
            }
            if (isSnapshot && trip.snapshotTravelDate != null && trip.snapshotFetchedAt != null) {
                Muted("تاريخ المصدر: غير مذكور · اتقرا يوم " + DateFormat.dmy(trip.snapshotFetchedAt))
            }
            when (val availability = trip.availability()) {
                is BusAvailability.Available -> {
                    val count = availability.seatsRemaining
                    SoftPill(if (count != null) "متاح · $count مقعد" else "متاح")
                }
                BusAvailability.SoldOut -> Amber("نفدت — الرحلة دي اتباعت")
                is BusAvailability.Uncertain -> Amber("التوافر غير مؤكد")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (trip.bookable && !isSnapshot) {
                    SmallButton("احجز رسميًا ↗", { uri.openUri(bookUrl) }, filled = true)
                } else if (isSnapshot) {
                    SmallButton("موقع الشركة ↗", { uri.openUri(bookUrl) })
                }
                if (trip.operator == BusOperatorIds.GOBUS && trip.tripDataId != null) {
                    SmallButton(
                        if (seatsOpen) "اخفي خريطة المقاعد ▲" else "خريطة المقاعد ▼",
                        {
                            seatsOpen = !seatsOpen
                            if (seatsOpen) vm.loadSeatMap(trip)
                        },
                    )
                }
            }
            if (seatsOpen) {
                when {
                    seatBusy.contains(trip.id) -> Muted("جارٍ قراءة خريطة المقاعد…")
                    else -> when (val map = seatMaps[trip.id]) {
                        null -> Muted("اضغط تاني لو الخريطة ما ظهرتش.")
                        is BusSeatMapResult.Failed -> {
                            Muted("خريطة المقاعد ما اتقرتش — جرّب تاني.")
                            SmallButton("جرّب تاني", { vm.loadSeatMap(trip) })
                        }
                        is BusSeatMapResult.Ok -> BusSeatMapView(map.map)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun BusSeatMapView(map: BusSeatMap) {
    val brand = LocalRafeeq.current.brand
    Inner {
        Muted("فاضي: ${map.free} من ${map.total} مقعد" + (if (map.unknown > 0) " · ${map.unknown} غير مؤكد" else ""))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            map.seats.sortedWith(compareBy({ it.row ?: Int.MAX_VALUE }, { it.col ?: Int.MAX_VALUE }, { it.no })).forEach { seat ->
                val (bg, fg) = when (seat.taken) {
                    false -> brand.copy(alpha = 0.12f) to brand
                    true -> lineColor() to mutedColor()
                    null -> amberText().copy(alpha = 0.18f) to amberText()
                }
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(bg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        seat.no.toString(), fontSize = 11.sp,
                        fontWeight = if (seat.taken == false) FontWeight.Bold else FontWeight.Normal, color = fg,
                    )
                }
            }
        }
        Muted("المقاعد دي لحظة القراءة بس — ممكن تتغير. الأخضر فاضي، والرمادي محجوز، والأصفر غير مؤكد.")
    }
}
