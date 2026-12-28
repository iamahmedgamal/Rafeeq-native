package eg.rafeeq.app.transit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.bus.BusSeat
import eg.rafeeq.app.transit.bus.BusSeatMap
import eg.rafeeq.app.transit.bus.BusSeatState
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.honestSeatCount
import eg.rafeeq.app.transit.bus.seatGeometry
import eg.rafeeq.app.ui.kit.RafeeqMotion
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText
import java.math.BigDecimal
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** How many seats one family can take in one go. */
private const val MAX_SEATS = 6

/**
 * GoBus's own seat map, as a bottom sheet over the trip card.
 *
 * The map is drawn where the operator draws it: every seat is placed from the answer's `PosX`/`PosY`, scaled once so
 * the widest row fills the sheet's width, never on an invented grid. That matters because the buses differ — 2+1 and
 * 2+2, and the Super Jet / VIP coaches carry a toilet, door and TV block in the middle — and the coordinates already
 * leave that hole empty. A grid would put seats where the bus has none (main, 22 Dec).
 *
 * A seat is as large as the room between two rows allows ([seatGeometry]), not a fixed 48dp: the operator steps 40
 * units between rows and 60 across, so a fixed seat overlapped its neighbour on a 360dp screen.
 *
 * The count above the map is the operator's `RemainChairs` and appears only while the grid agrees with it
 * ([honestSeatCount]): no counting rule reproduces it on every trip, so a number the screen worked out itself would
 * be a number nobody published.
 *
 * The sheet reads nothing and books nothing. Its one action hands the trip and the chosen seats to GoBus's own
 * booking site — Rafeeq cannot issue a ticket, so it does not pretend to (main, 22 Dec), and the button does not
 * name a seat it cannot carry into that site.
 */
@Composable
fun GoBusSeatSheet(
    trip: BusTrip,
    companyNameAr: String,
    receivedMap: BusSeatMap?,
    fareFresh: Boolean,
    busy: Boolean,
    failed: Boolean,
    notice: String?,
    onRetry: () -> Unit,
    onConfirm: (List<BusSeat>) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalRafeeq.current
    var now by remember(receivedMap) { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(receivedMap) {
        val read = receivedMap ?: return@LaunchedEffect
        val remaining = read.readAtMillis + 120_000L - System.currentTimeMillis()
        if (remaining > 0) kotlinx.coroutines.delay(remaining)
        now = System.currentTimeMillis()
    }
    val map = receivedMap?.takeIf { !busy && it.isForTrip(trip) && it.isCurrent(now) }
    var chosen by remember(trip.id, map?.readAtMillis) { mutableStateOf(emptySet<Int>()) }
    var capNotice by remember(trip.id) { mutableStateOf(false) }
    // The chosen seats, read back from the map so a seat that is no longer free cannot be carried forward.
    val chosenSeats = map?.takeIf { it.drawable }?.seats?.filter { it.no in chosen && it.selectable }.orEmpty()
    val honest = honestSeatCount(trip.seatsLeft.takeIf { fareFresh }, map)
    val total = chosenSeats.mapNotNull { it.priceEgp }.takeIf { it.size == chosenSeats.size }?.sum()

    // A dialog, not a Box inside the card: the sheet is opened from a card that sits inside a scrolling column,
    // so a plain overlay would be clipped to the card. The dialog also gives the scrim its own layer and its own
    // back-press handling.
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
            )
            AnimatedVisibility(
                visible = true,
                enter = slideInVertically(animationSpec = RafeeqMotion.spec(260)) { it } +
                    fadeIn(animationSpec = RafeeqMotion.spec(260)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .fillMaxHeight(0.85f)
                        .clip(RoundedCornerShape(topStart = RafeeqRadius.sheet, topEnd = RafeeqRadius.sheet))
                        .background(p.cardSurface)
                        .navigationBarsPadding()
                        .padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.md),
                ) {
                    // Fixed header: the trip it belongs to, so the sheet never floats over the board without an owner.
                    Text(
                        companyNameAr + " · " + trip.departHhMm().orEmpty().ifBlank { TransitServicesChrome.tr("الوقت مش مذكور") },
                        fontSize = RafeeqType.title,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        fontWeight = FontWeight.Bold,
                        color = p.onCardText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        trip.fromName + " ← " + trip.toName,
                        fontSize = RafeeqType.caption,
                        color = p.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // The date is on the sheet because the booking link cannot carry it: GoBus's search page rewrites
                    // its own date on load, so the traveller reads the day here and carries it over (verified in a
                    // browser, 22 Dec). Without this line the sheet would show a trip with no day on it.
                    eg.rafeeq.app.transit.bus.BusClassNames.display(trip.operator, trip.className)?.let { busClass ->
                        Text(busClass, fontSize = RafeeqType.label, color = p.onCardText)
                    }
                    trip.departAt?.take(10)?.let { day ->
                        Text(
                            TransitServicesChrome.tr("يوم السفر: {date}", mapOf("date" to day)),
                            fontSize = RafeeqType.caption,
                            color = p.onCardText,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(RafeeqSpacing.xs))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (honest != null && map != null) {
                            Text(
                                TransitServicesChrome.tr("المتاح: {free} من {total} مقعد", mapOf("free" to honest, "total" to map.total)),
                                fontSize = RafeeqType.body,
                                fontWeight = FontWeight.Bold,
                                color = p.brandText,
                            )
                        }
                        // A count the operator does not publish is said, not hidden (main, 22 Dec): the number
                        // appears only when the operator's figure matches the map, and the old code left the line
                        // out entirely, so the sheet went silent about availability. One sentence, no invented number.
                        else if (map != null) {
                            Text(
                                TransitServicesChrome.tr("العدد غير مؤكد من رد الشركة"),
                                fontSize = RafeeqType.caption,
                                color = p.mutedText,
                            )
                        }
                        Spacer(Modifier.width(RafeeqSpacing.sm))
                        trip.fareEgp?.takeIf { fareFresh }?.let {
                            Text(
                                TransitServicesChrome.tr("السعر: {price} ج.م", mapOf("price" to egp(it))),
                                fontSize = RafeeqType.body,
                                color = p.onCardText,
                            )
                        }
                    }
                    Spacer(Modifier.height(RafeeqSpacing.xs))
                    SeatLegend()
                    Spacer(Modifier.height(RafeeqSpacing.sm))

                    // The map is the only scrolling part; the header, legend and action stay put (main, 22 Dec).
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        when {
                            busy && map == null -> SeatSkeleton()
                            (failed || receivedMap != null && map == null) && !busy -> Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                                Text(
                                    if (receivedMap != null) TransitServicesChrome.tr("خريطة المقاعد قديمة أو مش تخص الرحلة دي — حدّثها.")
                                    else TransitServicesChrome.tr("خريطة الكراسي ما وصلتش من جو باص دلوقتي."),
                                    fontSize = RafeeqType.body,
                                    color = p.mutedText,
                                )
                                RfButtonSecondary(text = TransitServicesChrome.tr("جرّب تاني"), onClick = onRetry)
                            }
                            map == null -> Text(
                                TransitServicesChrome.tr("بقرأ خريطة الكراسي من جو باص…"),
                                fontSize = RafeeqType.body,
                                color = p.mutedText,
                            )
                            !map.drawable -> Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                                if (honest != null) Text(
                                    TransitServicesChrome.tr("المتاح: {free} من {total} مقعد", mapOf("free" to honest, "total" to map.total)),
                                    fontSize = RafeeqType.body,
                                    fontWeight = FontWeight.Bold,
                                    color = p.brandText,
                                )
                                else Text(
                                    TransitServicesChrome.tr("العدد غير مؤكد من رد الشركة"),
                                    fontSize = RafeeqType.caption,
                                    color = p.mutedText,
                                )
                                Text(
                                    TransitServicesChrome.tr("جو باص مابعتتش رسمة الكراسي للرحلة دي — العدد من ردها، والحجز عندها."),
                                    fontSize = RafeeqType.caption,
                                    color = p.mutedText,
                                )
                            }
                            else -> SeatMapCanvas(
                                map = map,
                                chosen = chosen,
                                onPick = { seat ->
                                    capNotice = false
                                    chosen = when {
                                        seat.no in chosen -> chosen - seat.no
                                        chosen.size >= MAX_SEATS -> {
                                            capNotice = true
                                            chosen
                                        }
                                        else -> chosen + seat.no
                                    }
                                },
                            )
                        }
                    }

                    val line = when {
                        notice != null -> notice
                        capNotice -> TransitServicesChrome.tr("6 كراسي بالكتير في المرة الواحدة.")
                        chosenSeats.isNotEmpty() && total != null -> TransitServicesChrome.tr(
                            "الكراسي: {seats} · الإجمالي {total} ج.م",
                            mapOf(
                                "seats" to chosenSeats.joinToString(" · ") { it.no.toString() },
                                "total" to egp(total),
                            ),
                        )
                        chosenSeats.isNotEmpty() -> TransitServicesChrome.tr("الكراسي: {seats}", mapOf("seats" to chosenSeats.joinToString(" · ") { it.no.toString() }))
                        else -> null
                    }
                    line?.let {
                        Text(
                            it,
                            fontSize = RafeeqType.caption,
                            color = if (notice != null) p.failure else p.onCardText,
                            modifier = Modifier.padding(top = RafeeqSpacing.xs),
                        )
                    }
                    Spacer(Modifier.height(RafeeqSpacing.sm))
                    // One action, and it is a handoff: the seats are chosen here, the ticket is issued by GoBus.
                    // The button names no seat, because the booking site is where a seat is really held.
                    RfButton(
                        text = if (chosenSeats.isEmpty()) {
                            TransitServicesChrome.tr("اختار كرسي الأول")
                        } else {
                            TransitServicesChrome.tr("احجز أونلاين ↗")
                        },
                        enabled = chosenSeats.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { if (chosenSeats.isNotEmpty()) onConfirm(chosenSeats) },
                    )
                }
            }
        }
    }
}

/** The four states, named, with the same shape the grid uses. */
@Composable
private fun SeatLegend() {
    Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        LegendChip(TransitServicesChrome.tr("متاح"), BusSeatState.FREE)
        LegendChip(TransitServicesChrome.tr("محجوز"), BusSeatState.TAKEN)
        LegendChip(TransitServicesChrome.tr("مش أونلاين"), BusSeatState.OFFLINE)
        LegendChip(TransitServicesChrome.tr("غير مؤكدة"), BusSeatState.UNKNOWN)
        LegendChip(TransitServicesChrome.tr("مختار"), null)
    }
}

@Composable
private fun LegendChip(label: String, state: BusSeatState?) {
    val p = LocalRafeeq.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(14.dp)) { SeatFace(seat = null, state = state, chosen = state == null, size = 14.dp) }
        Text(label, fontSize = RafeeqType.caption, color = p.mutedText)
    }
}

/** The map itself: absolute coordinates, one scale, and a seat only as large as the room between rows allows. */
@Composable
private fun SeatMapCanvas(map: BusSeatMap, chosen: Set<Int>, onPick: (BusSeat) -> Unit) {
    val minX = map.minX ?: 0
    val minY = map.minY ?: 0
    val spanX = ((map.maxX ?: 0) - minX).coerceAtLeast(1)
    val spanY = ((map.maxY ?: 0) - minY).coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val geometry = seatGeometry(
                widthDp = maxWidth.value,
                colSpanUnits = spanX,
                rowStepUnits = map.rowStep,
            )
            val seat = geometry.seatDp.dp
            val touch = geometry.touchDp.dp
            val height = seat + geometry.scaleDpPerUnit.dp * spanY.toFloat()
            Box(Modifier.fillMaxWidth().height(height)) {
                map.seats.forEach { seatModel ->
                    val x = seatModel.posX?.let { geometry.scaleDpPerUnit.dp * (it - minX).toFloat() } ?: return@forEach
                    val y = seatModel.posY?.let { geometry.scaleDpPerUnit.dp * (it - minY).toFloat() } ?: return@forEach
                    Box(
                        Modifier
                            .absoluteOffset(x = x, y = y)
                            // The touch target is at least as large as the row allows, up to 44dp, with the seat
                            // centred inside it: a 37dp seat on a 320dp screen still answers a thumb.
                            .size(touch)
                            .clickable(enabled = seatModel.selectable) { onPick(seatModel) },
                        contentAlignment = Alignment.Center,
                    ) {
                        SeatFace(seat = seatModel, state = seatModel.state, chosen = seatModel.no in chosen, size = seat)
                    }
                }
            }
        }
        Spacer(Modifier.height(RafeeqSpacing.sm))
        Text(
            TransitServicesChrome.tr("الرسمة من إحداثيات جو باص نفسها — الفراغ اللي في النص مكانه فاضي في العربية."),
            fontSize = RafeeqType.caption,
            color = LocalRafeeq.current.mutedText,
        )
    }
}

/** Muse's mint for the chosen seat, one value in every theme (22 Dec). */
private val SeatMint = Color(0xFFBDE5D9)

/** Ink that reads on [SeatMint] without depending on the theme. */
private val SeatMintInk = Color(0xFF10312B)

/**
 * One seat's face: free is a clear outline on the card, taken is a faded block with an X, an offline seat is a
 * transparent dashed outline, and the chosen seat is the mint. Shape separates them before colour does, so the map
 * still reads for someone who cannot tell the greys apart (main, 22 Dec).
 */
@Composable
private fun SeatFace(seat: BusSeat?, state: BusSeatState?, chosen: Boolean, size: Dp) {
    val p = LocalRafeeq.current
    val radius = if (size <= 16.dp) 4.dp else 12.dp
    val label = seat?.no?.toString().orEmpty()
    val description = when {
        chosen -> TransitServicesChrome.tr("كرسي {n} مختار", mapOf("n" to label))
        state == BusSeatState.FREE -> TransitServicesChrome.tr("كرسي {n} متاح", mapOf("n" to label))
        state == BusSeatState.TAKEN -> TransitServicesChrome.tr("كرسي {n} محجوز", mapOf("n" to label))
        state == BusSeatState.UNKNOWN -> TransitServicesChrome.tr("حالة كرسي {n} غير مؤكدة", mapOf("n" to label))
        else -> TransitServicesChrome.tr("كرسي {n} — مش معروض أونلاين", mapOf("n" to label))
    }
    val shape = RoundedCornerShape(radius)
    val modifier = Modifier
        .size(size)
        .clip(shape)
        .semantics { contentDescription = description }
        .then(
            when {
                chosen -> Modifier.background(SeatMint)
                    .drawBehind {
                        drawRoundRect(
                            color = p.brandText,
                            cornerRadius = CornerRadius(radius.toPx()),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                state == BusSeatState.FREE -> Modifier.background(p.cardSurface).drawBehind {
                    drawRoundRect(
                        color = p.mutedText,
                        cornerRadius = CornerRadius(radius.toPx()),
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
                state == BusSeatState.TAKEN -> Modifier.background(p.dividerLine.copy(alpha = 0.55f)).drawBehind {
                    val ink = p.mutedText.copy(alpha = 0.55f)
                    val s = 1.5.dp.toPx()
                    drawLine(ink, Offset(size.toPx() * 0.28f, size.toPx() * 0.28f), Offset(size.toPx() * 0.72f, size.toPx() * 0.72f), s)
                    drawLine(ink, Offset(size.toPx() * 0.72f, size.toPx() * 0.28f), Offset(size.toPx() * 0.28f, size.toPx() * 0.72f), s)
                }
                state == BusSeatState.UNKNOWN -> Modifier.background(p.dividerLine.copy(alpha = 0.33f)).drawBehind {
                    drawRoundRect(
                        color = p.mutedText,
                        cornerRadius = CornerRadius(radius.toPx()),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                else -> Modifier.background(Color.Transparent).drawBehind {
                    drawRoundRect(
                        color = p.mutedText.copy(alpha = 0.75f),
                        cornerRadius = CornerRadius(radius.toPx()),
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f), 0f),
                        ),
                    )
                }
            },
        )
    Box(modifier, contentAlignment = Alignment.Center) {
        if (state == BusSeatState.UNKNOWN && label.isEmpty()) {
            Text("?", fontSize = RafeeqType.caption, color = p.mutedText)
        } else if (label.isNotEmpty() && size > 16.dp) {
            Text(
                if (state == BusSeatState.UNKNOWN) "$label?" else label,
                fontSize = RafeeqType.caption,
                fontWeight = if (chosen || state == BusSeatState.FREE) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    chosen -> SeatMintInk
                    state == BusSeatState.TAKEN -> p.mutedText.copy(alpha = 0.55f)
                    state == BusSeatState.FREE -> p.onCardText
                    else -> p.mutedText
                },
            )
        }
    }
}

/** A quiet placeholder while the map is on its way: the shape of a coach, not a spinner. */
@Composable
private fun SeatSkeleton() {
    val p = LocalRafeeq.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(4) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(4) {
                    Box(
                        Modifier.size(44.dp)
                            .clip(RoundedCornerShape(RafeeqRadius.control))
                            .background(p.dividerLine.copy(alpha = 0.35f)),
                    )
                }
            }
        }
    }
}

private fun egp(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
