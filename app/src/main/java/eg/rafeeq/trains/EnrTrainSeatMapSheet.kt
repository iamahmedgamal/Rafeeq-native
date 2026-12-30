package eg.rafeeq.trains

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.ui.kit.RfAction
import eg.rafeeq.app.ui.kit.RfActionFamily
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EnrTrainSeatMapSheet(train: Train, onDismiss: () -> Unit) {
    val p = LocalRafeeq.current
    var attempt by remember(train) { mutableStateOf(0) }
    var loading by remember(train) { mutableStateOf(true) }
    var map by remember(train) { mutableStateOf<EnrTrainMap?>(null) }
    var expired by remember(train) { mutableStateOf(false) }
    // The sheet exists only after an explicit tap. No per-row or background map requests.
    LaunchedEffect(train, attempt) {
        loading = true
        map = null
        expired = false
        map = EnrSeatMapClient().fetch(train)
        loading = false
        // Live seats refresh by themselves while the sheet is open (Ahmed, 30 Dec 2026): every 60 s the map is read
        // again and replaces the old one in place. Only a reading that fails lets the old one age out, so a seat
        // count is never shown past its freshness window. Stops with the sheet (the effect's scope).
        while (map != null) {
            kotlinx.coroutines.delay(60_000)
            val next = runCatching { EnrSeatMapClient().fetch(train) }.getOrNull()
            if (next != null) map = next else { kotlinx.coroutines.delay(60_000); expired = true; break }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(TransitServicesChrome.tr("خريطة المقاعد") + " · " + ltr(train.number),
                    fontSize = eg.rafeeq.app.ui.theme.RafeeqType.body, fontWeight = FontWeight.ExtraBold)
                Text(TransitServicesChrome.tr("المقاعد لحظة القراءة بس — اتأكد وقت الحجز"),
                    color = p.mutedText, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption)
            }
            val live = map?.takeIf { !expired && bookingSeatsFresh(it.readAt, Instant.now()) }
            if (loading) item { Text(TransitServicesChrome.tr("جارٍ قراءة خريطة المقاعد…"), fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption) }
            else if (live == null) item { Text(TransitServicesChrome.tr("خريطة المقاعد ما اتقرتش — جرّب تاني."), fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption) }
            else items(live.coaches, key = { it.id }) { coach -> EnrCoachLayout(coach) }
            if (!loading) item {
                RfAction(family = RfActionFamily.Secondary,
                    text = TransitServicesChrome.tr("اتأكد من المقاعد دلوقتي"),
                    onClick = { attempt++ }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun EnrCoachLayout(coach: EnrCoachMap) {
    val p = LocalRafeeq.current
    val seats = coach.seats
    val x0 = seats.minOf { it.x }; val y0 = seats.minOf { it.y }
    // Preserve official spatial coordinates, not seat-number-based guesses. Enlarge when
    // two official points are close; horizontally scroll rather than compressing the map.
    val minGap = seats.flatMap { a -> seats.mapNotNull { b ->
        if (a == b) null else maxOf(kotlin.math.abs(a.x - b.x), kotlin.math.abs(a.y - b.y)).takeIf { it > 0.0 }
    } }.minOrNull() ?: 60.0
    val scale = (30.0 / minGap).coerceAtLeast(0.35)
    val width = (seats.maxOf { it.x } - x0) * scale + 30.0
    val height = (seats.maxOf { it.y } - y0) * scale + 30.0
    // Very unusual geometry is still represented as real numbered seats, never invented geometry.
    val drawMap = width <= 4000.0 && height <= 600.0
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text((if (Strings.lang == "en") "Coach " else "عربة ") + ltr(coach.coach) + " · " +
            EnrStations.classAr(coach.classCode) + " · " + TransitServicesChrome.tr("{count} مقعد متاح",
                mapOf("count" to ltr(seats.count { it.state == EnrPlaceState.AVAILABLE }.toString()))),
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        // ENR coordinates are not mirrored with device RTL.
        if (drawMap) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(Modifier.horizontalScroll(rememberScrollState()).width(width.toFloat().dp).height(height.toFloat().dp)) { // edge-gate: allow a coach plan is the source's own fixed geometry (x/y per seat); wrapping it would destroy the plan, and the scroll is the only way every seat stays reachable
                seats.forEach { seat ->
                    EnrSeatCell(seat, Modifier.offset(x = ((seat.x - x0) * scale).toFloat().dp,
                        y = ((seat.y - y0) * scale).toFloat().dp))
                }
            }
        } else {
            seats.chunked(8).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.forEach { EnrSeatCell(it, Modifier) } }
            }
        }
        Text(TransitServicesChrome.tr("متاح") + " · " + TransitServicesChrome.tr("محجوز") + " · " +
            (if (Strings.lang == "en") "Unavailable" else "غير متاح"), color = p.mutedText, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption)
    }
}

@Composable
private fun EnrSeatCell(seat: EnrPlace, modifier: Modifier) {
    val p = LocalRafeeq.current
    val label = when (seat.state) {
        EnrPlaceState.AVAILABLE -> TransitServicesChrome.tr("متاح")
        EnrPlaceState.SOLD -> TransitServicesChrome.tr("محجوز")
        EnrPlaceState.UNAVAILABLE -> if (Strings.lang == "en") "Unavailable" else "غير متاح"
    }
    val border = when (seat.state) {
        EnrPlaceState.AVAILABLE -> p.brandText
        EnrPlaceState.SOLD -> p.mutedText
        EnrPlaceState.UNAVAILABLE -> p.mutedText.copy(alpha = 0.45f)
    }
    val shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.small)
    Box(modifier.size(27.dp)
        .background(if (seat.state == EnrPlaceState.AVAILABLE) p.brandText.copy(alpha = 0.15f) else Color.Transparent, shape)
        .border(if (seat.state == EnrPlaceState.SOLD) 2.dp else 1.dp, border, shape)
        .semantics { contentDescription = seat.number + ", " + label },
        contentAlignment = Alignment.Center) {
        Text(ltr(seat.number), color = border, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
