package eg.rafeeq.app.transit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.bus.BusSeat
import eg.rafeeq.app.transit.bus.BusSeatMap
import eg.rafeeq.app.transit.bus.BusSeatState
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.honestSeatCount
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

/**
 * GoBus's own seat map, as a bottom sheet over the trip card.
 *
 * The map is drawn where the operator draws it: every seat is placed from the answer's `PosX`/`PosY`, scaled once so
 * the widest row fills the sheet's width, never on an invented grid. That matters because the buses differ — 2+1 and
 * 2+2, and the Super Jet / VIP coaches carry a toilet, door and TV block in the middle — and the coordinates already
 * leave that hole empty. A grid would put seats where the bus has none (main, 22 Dec).
 *
 * The count above the map is the operator's `RemainChairs` and appears only while the grid agrees with it
 * ([honestSeatCount]): no counting rule reproduces it on every trip, so a number the screen worked out itself would
 * be a number nobody published.
 *
 * The sheet reads nothing and books nothing. It is opened with a map that the view model fetched when the sheet
 * opened, and its one action hands the trip and the chosen seat to GoBus's own booking site — Rafeeq cannot issue a
 * ticket, so it does not pretend to (main, 22 Dec).
 */
@Composable
fun GoBusSeatSheet(
    trip: BusTrip,
    companyNameAr: String,
    map: BusSeatMap?,
    busy: Boolean,
    failed: Boolean,
    notice: String?,
    onRetry: () -> Unit,
    onConfirm: (BusSeat) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalRafeeq.current
    var chosen by remember(trip.id) { mutableStateOf<Int?>(null) }
    // The seat the traveller picked, read back from the map so a seat that is no longer free cannot be named.
    val chosenSeat = map?.seats?.firstOrNull { it.no == chosen }?.takeIf { it.selectable }
    val honest = honestSeatCount(trip.seatsLeft, map)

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
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { onDismiss() },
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
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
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
                Spacer(Modifier.height(RafeeqSpacing.xs))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (honest != null && map != null) {
                        Text(
                            TransitServicesChrome.tr("متاح {free} من {total} مقعد", mapOf("free" to honest, "total" to map.total)),
                            fontSize = RafeeqType.body,
                            fontWeight = FontWeight.Bold,
                            color = p.brandText,
                        )
                    }
                    Spacer(Modifier.width(RafeeqSpacing.sm))
                    trip.fareEgp?.let {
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
                        failed && map == null -> Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                            Text(
                                TransitServicesChrome.tr("خريطة الكراسي ما وصلتش من جو باص دلوقتي."),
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
                                TransitServicesChrome.tr("متاح {free} من {total} مقعد", mapOf("free" to honest, "total" to map.total)),
                                fontSize = RafeeqType.body,
                                fontWeight = FontWeight.Bold,
                                color = p.brandText,
                            )
                            Text(
                                TransitServicesChrome.tr("جو باص مابعتتش رسمة الكراسي للرحلة دي — العدد من ردها، والحجز عندها."),
                                fontSize = RafeeqType.caption,
                                color = p.mutedText,
                            )
                        }
                        else -> SeatMapCanvas(
                            map = map,
                            chosen = chosenSeat?.no,
                            onPick = { seat -> chosen = if (chosen == seat.no) null else seat.no },
                        )
                    }
                }

                notice?.let {
                    Text(
                        it,
                        fontSize = RafeeqType.caption,
                        color = p.failure,
                        modifier = Modifier.padding(top = RafeeqSpacing.xs),
                    )
                }
                Spacer(Modifier.height(RafeeqSpacing.sm))
                // One action, and it is a handoff: the seat is chosen here, the ticket is issued by GoBus.
                val label = when {
                    chosenSeat == null -> TransitServicesChrome.tr("اختار كرسي الأول")
                    else -> TransitServicesChrome.tr("كمّل الحجز عند جو باص · كرسي {n}", mapOf("n" to chosenSeat.no)) +
                        (chosenSeat.priceEgp?.let { " · " + egp(it) + " " + TransitServicesChrome.tr("ج.م") } ?: "")
                }
                RfButton(
                    text = label,
                    enabled = chosenSeat != null,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { chosenSeat?.let(onConfirm) },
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

/** The map itself: absolute coordinates, one scale, seats at 48dp. */
@Composable
private fun SeatMapCanvas(map: BusSeatMap, chosen: Int?, onPick: (BusSeat) -> Unit) {
    val minX = map.minX ?: 0
    val minY = map.minY ?: 0
    val spanX = ((map.maxX ?: 0) - minX).coerceAtLeast(1)
    val spanY = ((map.maxY ?: 0) - minY).coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // One scale for the whole map: the widest row fills the width minus the sheet's 16dp sides and one seat,
            // so a 4-column coach and a 2+1 coach both read as their own bus, and the aisle stays where it is.
            val scale = ((maxWidth - 32.dp - SeatSize) / spanX.toFloat()).coerceAtLeast(0.30.dp)
            val height = SeatSize + scale * spanY.toFloat()
            Box(Modifier.fillMaxWidth().height(height)) {
                map.seats.forEach { seat ->
                    val x = seat.posX?.let { scale * (it - minX).toFloat() } ?: 0.dp
                    val y = seat.posY?.let { scale * (it - minY).toFloat() } ?: 0.dp
                    Box(
                        Modifier
                            .offset(x = x, y = y)
                            .size(SeatSize)
                            .clickable(enabled = seat.selectable) { onPick(seat) },
                    ) {
                        SeatFace(seat = seat, state = seat.state, chosen = seat.no == chosen, size = SeatSize)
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

private val SeatSize = 48.dp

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
        if (label.isNotEmpty() && size > 16.dp) {
            Text(
                label,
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
                        Modifier.size(SeatSize)
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.dividerLine.copy(alpha = 0.35f)),
                    )
                }
            }
        }
    }
}

private fun egp(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
