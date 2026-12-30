package eg.rafeeq.trains

import androidx.compose.foundation.layout.widthIn
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.subtleText

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * The trains screens, drawn to the locked design (Ahmed, 21 Dec 2026, screens s1–s4).
 *
 * The design is the contract: its CSS carries every number, and those numbers are used here as they are — card
 * 15dp radius, 1dp border, no shadow, 11dp/13dp padding, 14sp/800 times, 11sp/400 labels, 9dp between the time
 * columns, the 11dp line with an 11dp ring at departure and an 11dp dot at arrival, the 12sp/800 price chip on a
 * 10% accent wash, the 1dp divider, and the 4dp/7dp footer with its two 12sp/700 actions.
 *
 * Colours come from the theme's roles, not from the mock's hex values, so the same layout reads in the light theme
 * too: the mock's surface is [RafeeqPalette.card], its line is [RafeeqPalette.dividerLine], secondary text is
 * [RafeeqPalette.mutedText], tertiary is [RafeeqPalette.subtleText] and the accent is [RafeeqPalette.brandText].
 *
 * Everything a person could be misled by is decided by [TrainsDesignLogic] — a pure object, unit-tested — not by
 * this file: what the price says, whether the seats may be shown, whether a train is a sleeper that the railway
 * site cannot sell, and which day a chip stands for.
 */

// ── Pure decisions ────────────────────────────────────────────────────────────

/** Where «احجز أونلاين» sends a person. */
enum class BookTarget { RAILWAY, SLEEPER_APP }

object TrainsDesignLogic {
    /** The railway's own Arabic booking page (Ahmed, 21 Dec: checked that it opens and carries the booking form). */
    const val RAILWAY_BOOKING = "https://obs.enr.gov.eg/o-city/obs/enr/railway/ar/booktickets"

    /** The sleeper trains' own app, which is the only place a sleeper berth is sold. */
    const val SLEEPER_PACKAGE = "com.ernst.app"
    const val SLEEPER_MARKET = "market://details?id=com.ernst.app"
    const val SLEEPER_STORE = "https://play.google.com/store/apps/details?id=com.ernst.app"

    /** الأبجدية العربية بترتيبها المعروف — المرجع الوحيد لترتيب أسماء المحطات. */
    private const val ARABIC_ORDER = "ابتثجحخدذرزسشصضطظعغفقكلمنهوي"

    /**
     * مفتاح ترتيب عربي لاسم محطة (أحمد، 21 ديسمبر 2026): «ال» التعريف في أول الاسم مش بتفرق، و«أ/إ/آ/ا»
     * حرف واحد، و«ة/ه» و«ى/ي/ئ» و«ؤ/و» كمان — عشان الترتيب يطلع أبجدي عربي حقيقي، مش ترتيب أكواد الحروف
     * اللي كان بيدّي أبوتشت · أسوان · أسيوط · الأقصر · إدفو · الإسكندرية · إسنا (شكل عشوائي).
     */
    fun arabicSortKey(raw: String): String {
        var name = raw.trim()
        if (name.length > 2 && name.startsWith("ال")) name = name.substring(2)
        val key = StringBuilder()
        for (ch in name) {
            if (ch.isWhitespace()) continue
            val letter = when (ch) {
                'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> 'ا'
                'ة' -> 'ه'
                'ى', 'ئ' -> 'ي'
                'ؤ' -> 'و'
                else -> ch
            }
            val rank = ARABIC_ORDER.indexOf(letter)
            if (rank >= 0) key.append(rank.toString().padStart(2, '0')) else key.append("99").append(letter)
        }
        return key.toString()
    }

    /**
     * The sleeper is not sold on the railway's booking site (the site has no sleeper fare at all), so a sleeper
     * goes to the operator's app. Decided from the class label the booking reply supplied — never from the train
     * number, which says nothing about the class.
     */
    fun bookTarget(train: Train): BookTarget =
        if (train.classes.any { EnrStations.classAr(it).contains("نوم") }) BookTarget.SLEEPER_APP
        else BookTarget.RAILWAY

    /** The class whose name and fare the card carries: the cheapest one with a fare, else the first one. */
    fun shownClass(train: Train, selectedClass: String): TrainClassAvailability? {
        val rows = classesForFilter(train.classes, selectedClass)
        return rows.minByOrNull { it.fareEgp ?: Double.MAX_VALUE } ?: rows.firstOrNull()
    }

    /**
     * The card's price chip: the cheapest fare of the class it names, prefixed «من» when the train carries more
     * than one class (the cheapest is a starting point, not the ticket). Null when no fare came back — the card
     * then says nothing about money rather than printing a guess.
     */
    fun priceText(train: Train, selectedClass: String): String? {
        val rows = classesForFilter(train.classes, selectedClass)
        val cheapest = rows.mapNotNull { it.fareEgp }.minOrNull() ?: return null
        val text = TrainFare.text(cheapest)
        return if (rows.size > 1) TransitServicesChrome.tr("من {fare}", mapOf("fare" to text)) else text
    }

    /** The explicit availability state; zero/missing is never silently hidden or presented as sold out. */
    fun seatsText(train: Train, selectedClass: String, availabilityKnown: Boolean = true): String {
        val seats = boardSeats(train, selectedClass, availabilityKnown)
        return when (seats.kind) {
            TrainBoardSeatKind.AVAILABLE -> TransitServicesChrome.tr("{count} مقعد متاح", mapOf("count" to ltr(seats.count.toString())))
            TrainBoardSeatKind.SOLD_OUT -> TransitServicesChrome.tr("نفدت المقاعد")
            TrainBoardSeatKind.COUNTER_ZERO -> TransitServicesChrome.tr("العداد رجع صفر — اتأكد في الحجز")
            TrainBoardSeatKind.UNKNOWN -> TransitServicesChrome.tr("المقاعد غير مؤكدة — اتأكد وقت الحجز")
        }
    }

    /** "61 محطة" — only when the stop list is actually in hand. */
    fun stationsCountText(stops: List<TrainStop>?): String? {
        val n = stops?.size ?: return null
        if (n <= 0) return null
        // The Arabic count agrees with its noun: one station, two, three-to-ten, eleven and up (Muse, 21 Dec).
        val key = when (n) {
            1 -> "محطة واحدة"
            2 -> "محطتان"
            in 3..10 -> "{count} محطات"
            else -> "{count} محطة"
        }
        return TransitServicesChrome.tr(key, mapOf("count" to ltr(n.toString())))
    }

    /** Which day chip a travel date is: 0 today, 1 tomorrow, 2 the day after, -1 anything else. */
    fun dayOffset(date: LocalDate, today: LocalDate): Int {
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, date)
        return if (days in 0L..2L) days.toInt() else -1
    }

    /** How many filters are actually on. The badge counts filters, not chips. */
    fun activeFilters(dayPart: DayPart?, afterMinutes: Int?, availableOnly: Boolean): Int =
        (if (dayPart != null) 1 else 0) + (if (afterMinutes != null) 1 else 0) + (if (availableOnly) 1 else 0)
}

/**
 * Cairo wall-clock time, the same clock the rest of the trains screens use.
 *
 * Only the digits are isolated, never the whole «2:25 م»: wrapping the marker in the same LTR isolate put it on
 * the wrong side and the time read backwards (Muse, 21 Dec 2026).
 */
internal fun designTime(iso: String): String =
    TrainClock.of(iso, english = Strings.lang == "en").replace(Regex("[0-9][0-9:]*"), "\u2066$0\u2069")

/** True when the arrival lands on the day after the departure. */
private fun designNextDay(train: Train): Boolean {
    // Egypt-scoped on purpose (build review, 25 Dec): these are ENR trains, every timestamp in the feed is written in
    // Egypt's offset, and the question is "does this train arrive on the next Egyptian day". Reading the date off each
    // timestamp's own offset compared two instants that could carry different offsets; Cairo is the one clock the
    // railway itself runs on, so both dates are taken there.
    val zone = java.time.ZoneId.of("Africa/Cairo")
    val dep = runCatching { java.time.OffsetDateTime.parse(train.departIso).atZoneSameInstant(zone).toLocalDate() }.getOrNull()
    val arr = runCatching { java.time.OffsetDateTime.parse(train.arriveIso).atZoneSameInstant(zone).toLocalDate() }.getOrNull()
    return dep != null && arr != null && arr > dep
}

/** "17 س 5 د" — the card's duration, hours then minutes. */
internal fun designDuration(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 && m > 0 -> "${ltr(h.toString())} س ${ltr(m.toString())} د"
        h > 0 -> "${ltr(h.toString())} س"
        else -> "${ltr(m.toString())} د"
    }
}

// ── Shared bits ───────────────────────────────────────────────────────────────

private val CardShape = RoundedCornerShape(RafeeqRadius.row)

/** The mock's card: surface, 1dp line, 15dp radius, no shadow, 15dp side margins and 6dp between cards. */
@Composable
internal fun DesignCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val p = LocalRafeeq.current
    Box(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(p.card)
            .border(1.dp, p.dividerLine, CardShape),
    ) { content() }
}

// ── Route card ────────────────────────────────────────────────────────────────

/**
 * The one route the whole screen answers for. The two station names are the way to change it — each opens the
 * station sheet — and the line under them is the screen's single "when": the next departure, or the timetable the
 * detail screen is showing.
 */
@Composable
fun TrainRouteCard(
    fromName: String,
    toName: String,
    nextLine: String,
    calendarIcon: Boolean,
    onPickFrom: (() -> Unit)? = null,
    onPickTo: (() -> Unit)? = null,
    // The day itself is a control, not a label: the three chips are the quick path and this opens the calendar
    // (Ahmed, 21 Dec 2026).
    onPickDate: (() -> Unit)? = null,
    /**
     * The glyph in front of [nextLine]. A clock belongs beside a duration («مدة تقديرية: 12 دقيقة»); beside an
     * instruction («اختار محطة الركوب والنزول…») it promised a schedule that line does not carry (main, 25 Dec,
     * from the ten-shot review). Callers that pass an instruction line set this false; every other call keeps the
     * clock it has always drawn.
     */
    leadingGlyph: Boolean = true,
    /** Horizontal inset this card adds itself; the trains lists want 15dp, a padded section passes 0.dp. */
    horizontalInset: androidx.compose.ui.unit.Dp = 16.dp,
    /**
     * The control that swaps the two stations, drawn between them (muse, 24 Dec). It replaces the arrow rather than
     * sitting beside the card: outside the card it took 48dp plus its gap off the row and pushed both fields 28dp
     * off the page's centre, which is the whole defect it looked like an inset. Null keeps the plain arrow.
     */
    swapSlot: (@Composable () -> Unit)? = null,
) {
    val p = LocalRafeeq.current
    // The horizontal inset is the caller's (main, 22 Dec, list item 6): the card carried 15dp of its own on top of
    // the 16dp its container already gives it, so on the transit screen the stations card sat ~11dp narrower on each
    // side than the section grid above it. The trains lists keep 15dp - they have no container padding - and the
    // transit section, which already sits in the scaffold's 16dp, passes 0.dp so the card lines up with the grid.
    Column(Modifier.padding(horizontal = horizontalInset).padding(top = 4.dp)) {
        DesignCard {
            Column {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onPickFrom != null) StationCaret(p.subtleText)
                    Text(
                        fromName,
                        fontSize = 14.sp, lineHeight = RafeeqType.lineHeight(14.sp), fontWeight = FontWeight.ExtraBold,
                        color = p.onCard, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            // Equal halves, not content width (main, 23 Dec, measured on the transit screen):
                            // «محطة الركوب» drew 293px against «محطة النزول» 274px, so the row read lopsided and
                            // the card's two fields were two different controls. Both slots take the same weight,
                            // so the pair is symmetric whatever the two names are.
                            .weight(1f)
                            .clip(RoundedCornerShape(RafeeqRadius.small))
                            .then(if (onPickFrom != null) Modifier.clickable { onPickFrom() } else Modifier)
                            .padding(vertical = 2.dp),
                    )
                    // From -> to follows reading direction: left in Arabic, right in English. When the swap control
                    // is here it takes the arrow's place, so the two fields stay symmetric around one centred
                    // target instead of around a glyph.
                    if (swapSlot != null) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { swapSlot() }
                    } else {
                        Text(if (LocalLayoutDirection.current == LayoutDirection.Rtl) "←" else "→", fontSize = 13.sp, lineHeight = RafeeqType.lineHeight(13.sp), color = p.brandText)
                    }
                    Text(
                        toName,
                        fontSize = 14.sp, lineHeight = RafeeqType.lineHeight(14.sp), fontWeight = FontWeight.ExtraBold,
                        color = p.onCard, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(RafeeqRadius.small))
                            .then(if (onPickTo != null) Modifier.clickable { onPickTo() } else Modifier)
                            .padding(vertical = 2.dp),
                    )
                    if (onPickTo != null) StationCaret(p.subtleText)
                }
                // Divider inset to the card's content edge (16, one value with the row above it), not edge-to-edge.
                // The line breaks around the swap target instead of running under it (main, 24 Dec): two segments
                // of equal weight with the target's own 48 between them, so the break is centred by construction and
                // does not depend on how wide the two station names happen to be.
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(1.dp).background(p.dividerLine))
                    // Width only: a sized Spacer would make this row 48 tall and add 47dp of height to the card.
                    if (swapSlot != null) Spacer(Modifier.width(48.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(p.dividerLine))
                }
                // The whole line is the date control at a 48dp target; the calendar glyph alone was a 20dp
                // tap target (lane B, 22 Dec). The glyph stays as the cue, the row carries the action.
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .then(
                            if (onPickDate != null) Modifier
                                .clickable(role = Role.Button) { onPickDate() }
                                .semantics { contentDescription = TransitServicesChrome.tr("اختار اليوم") }
                            else Modifier,
                        )
                        .padding(horizontal = 16.dp).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    // No duplicate calendar: when the date button at the end
                    // already carries it, the leading slot stays empty.
                    if (leadingGlyph && !(calendarIcon && onPickDate != null)) Icon(
                        painterResource(if (calendarIcon) R.drawable.rf_calendar else R.drawable.rf_clock),
                        contentDescription = null,
                        tint = p.mutedText,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        nextLine,
                        fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.SemiBold,
                        color = p.subtleText, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (onPickDate != null) {
                        Icon(
                            painterResource(R.drawable.rf_calendar),
                            contentDescription = null,
                            tint = p.brandText,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The small chevron that says a station name can be changed (Muse, 21 Dec). */
@Composable
private fun StationCaret(color: Color) {
    Canvas(Modifier.size(12.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()
        drawLine(color, Offset(w * 0.25f, h * 0.4f), Offset(w * 0.5f, h * 0.65f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.5f, h * 0.65f), Offset(w * 0.75f, h * 0.4f), stroke, StrokeCap.Round)
    }
}

// ── Day chips + filter ────────────────────────────────────────────────────────

/**
 * The three days the board answers for, and the filter that narrows it. A chip is the search: tapping one reloads
 * the board for that day through the same route the card owns, and an active filter reads as the selected chip with its count in the label.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrainDayChips(
    date: LocalDate,
    today: LocalDate,
    filterCount: Int,
    onPickDay: (LocalDate) -> Unit,
    onFilter: () -> Unit,
) {
    val selected = TrainsDesignLogic.dayOffset(date, today)
    val days = listOf(
        TransitServicesChrome.tr("النهاردة") to today,
        TransitServicesChrome.tr("بكرة") to today.plusDays(1),
        TransitServicesChrome.tr("بعد بكرة") to today.plusDays(2),
    )
    // One chip shape for the days and the filter (lane B, 22 Dec): the days were 36dp field-radius boxes
    // with a solid brand fill and the filter a second box with a brass count badge — two shapes, both
    // under the 48dp floor. RfAction small+chip is the selection chip everywhere else (48, padding 16,
    // pill from the kit, selected = wash + 1.5 border + heavier weight). An active filter reads as the
    // selected state and carries its count in the label; no badge box of its own.
    // Wrapping, not squeezing: three weighted chips plus the filter at 320dp left each day ~59dp, and
    // «بعد بكرة» ellipsised inside its own chip. The days keep an equal 88dp floor and the filter wraps
    // under them only when the row truly runs out (320dp / EN / large font).
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        days.forEachIndexed { index, (label, day) ->
            eg.rafeeq.app.ui.kit.RfAction(
                label,
                onClick = { onPickDay(day) },
                modifier = Modifier.widthIn(min = 88.dp),
                family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
                small = true,
                chip = true,
                selected = selected == index,
            )
        }
        eg.rafeeq.app.ui.kit.RfFilterTrigger(
            label = TransitServicesChrome.tr("فلترة"),
            activeCount = filterCount,
            onClick = onFilter,
        )
    }
}

/**
 * «18 قطارًا · 22 ديسمبر»: the count and the absolute day in one phrase. The board folds it into the route
 * card's line instead of spending a fifth block on it before the first train (lane B, 22 Dec); the wording
 * lives here so the card and any standalone row can never disagree.
 */
internal fun trainCountText(count: Int, date: LocalDate): String {
    // The date itself, not the relative word: the day chips above already say «النهاردة» / «بكرة», and the line
    // read «18 قطارًا · النهارده» (main, 21 Dec 2026 — shot 70).
    val day = eg.rafeeq.app.transit.DateFormat.travelDayShort(date)
    val trains = TransitServicesChrome.tr(
        when (count) {
            0 -> "مفيش قطارات"
            1 -> "قطار واحد"
            2 -> "قطاران"
            in 3..10 -> "{count} قطارات"
            else -> "{count} قطارًا"
        },
        mapOf("count" to ltr(count.toString())),
    )
    return "$trains · $day"
}

/** The standalone count line, kept for surfaces that have no route card to fold it into. */
@Composable
fun TrainCountRow(count: Int, date: LocalDate, onClick: (() -> Unit)? = null) {
    val p = LocalRafeeq.current
    Text(
        trainCountText(count, date),
        fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Medium,
        color = p.mutedText,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 16.dp)
            .padding(top = 11.dp, bottom = 2.dp),
    )
}

// ── The train card ────────────────────────────────────────────────────────────

/**
 * One train, exactly as the mock lays it out: number and class, the two ends with the run between them, the fare,
 * a divider, and the two actions.
 *
 * A timetable-only train (no booking reply) is the same card with the fare row replaced by the reason it carries
 * no money, and one action — the stops. It never shows a price, a seat count or a book button.
 */
@Composable
fun DesignTrainCard(
    train: Train,
    selectedClass: String,
    stops: List<TrainStop>?,
    departed: Boolean = false,
    onStations: () -> Unit,
    onBook: () -> Unit,
    availabilityKnown: Boolean = true,
    onSeatMap: (() -> Unit)? = null,
) {
    val p = LocalRafeeq.current
    val shown = TrainsDesignLogic.shownClass(train, selectedClass)
    // The class from the reply, and the train type beside it when the source published one.
    val classLabel = listOfNotNull(
        shown?.let { EnrStations.classAr(it) },
        train.typeAr?.takeIf { it.isNotBlank() },
    ).distinct().joinToString(" · ").takeIf { it.isNotBlank() }
    val price = if (train.onSale) TrainsDesignLogic.priceText(train, selectedClass) else null
    val seats = TrainsDesignLogic.seatsText(train, selectedClass, availabilityKnown)
    val stationCount = TrainsDesignLogic.stationsCountText(stops)
    val nextDay = designNextDay(train)

    Column(Modifier.padding(horizontal = 16.dp).padding(vertical = 6.dp)) {
        DesignCard {
            Column {
                // Header: «قطار 80» then the class the booking reply named.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        TransitServicesChrome.tr("قطار {number}", mapOf("number" to ltr(train.number))),
                        fontSize = 14.sp, lineHeight = RafeeqType.lineHeight(14.sp), fontWeight = FontWeight.ExtraBold, color = p.onCard,
                        maxLines = 1,
                    )
                    if (departed) {
                        Text(
                            TransitServicesChrome.tr("قامت"),
                            fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold,
                            color = p.mutedText, maxLines = 1,
                        )
                    }
                    if (!classLabel.isNullOrBlank()) {
                        Text(
                            TransitServicesChrome.tr(classLabel),
                            fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.SemiBold,
                            color = p.subtleText, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // The run: departure at the start, arrival at the end, duration and the line between them.
                // Each end is as wide as its content, capped so the middle keeps its room: the cap is
                // what is left of the row after the two 9dp gaps and a 72dp middle, halved, inside
                // 88..120dp. At 320dp the row is 264dp (15dp card margins + 13dp row padding a side),
                // so the cap is 88dp and the middle keeps at least 70dp; at 393dp the row is 337dp
                // and the cap is the old 120dp, so the approved card is unchanged there.
                androidx.compose.foundation.layout.BoxWithConstraints(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 9.dp),
                ) {
                    val endMax = ((maxWidth - 18.dp - 72.dp) / 2).coerceIn(88.dp, 120.dp)
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                    TimeEnd(
                        label = TransitServicesChrome.tr("قيام"),
                        time = designTime(train.departIso),
                        station = train.from.displayName(),
                        alignEnd = false,
                        plusDay = false,
                        maxWidth = endMax,
                    )
                    Column(
                        Modifier.weight(1f).padding(top = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            designDuration(train.durationMin),
                            fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText, maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                        RunLine(ring = p.brandText, dot = p.brandText, bar = p.dividerLine, fill = p.card)
                        if (stationCount != null) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                stationCount,
                                fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText,
                                maxLines = 1, textAlign = TextAlign.Center,
                            )
                        }
                    }
                    TimeEnd(
                        label = TransitServicesChrome.tr("وصول"),
                        time = designTime(train.arriveIso),
                        station = train.to.displayName(),
                        alignEnd = true,
                        plusDay = nextDay,
                        maxWidth = endMax,
                    )
                    }
                }
                // The fare: a chip when the reply carried one, and the seats beside it. The row exists only
                // when there is something true to say (review, 25 Dec): it was made unconditional, so a
                // timetable-only card - no price, no booking reply - carried a line of «المقاعد غير مؤكدة»
                // under every train and the board read as noise instead of information.
                // A train on sale always says what it knows about seats (Ahmed, 25 Dec, on build 488): a card with
                // no fare and no booking reply used to drop the row, so the board said nothing at all. Now it says
                // «المقاعد غير مؤكدة — اتأكد وقت الحجز» instead of staying silent. A timetable-only row (not on
                // sale) still carries no seat line, because it has no seats to speak about.
                if (price != null || availabilityKnown || train.onSale) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (price != null) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(RafeeqRadius.small))
                                    .background(p.brandText.copy(alpha = 0.10f))
                                    .border(1.dp, p.brandText.copy(alpha = 0.25f), RoundedCornerShape(RafeeqRadius.small))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    price,
                                    fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.ExtraBold,
                                    color = p.brandText, maxLines = 1,
                                )
                            }
                        }
                        if (seats.isNotBlank()) {
                            Text(
                                seats,
                                modifier = Modifier.weight(1f),
                                fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Medium,
                                color = p.mutedText, maxLines = 3,
                            )
                        }
                    }
                }
                if (onSeatMap != null) {
                    eg.rafeeq.app.ui.kit.RfAction(
                        family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
                        text = TransitServicesChrome.tr("خريطة المقاعد"),
                        onClick = onSeatMap,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                Box(Modifier.fillMaxWidth().padding(top = 11.dp).height(1.dp).background(p.dividerLine))
                // Footer: the stops at the start, the booking at the end.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 7.dp).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    // Two actions on every card: the stops and the booking. The booking is the reason the card
                    // exists, so a timetable row carries it too (Ahmed, 21 Dec 2026).
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        Modifier
                            // وزن، مش عرض كامل: زر الحجز لازم ياخد مكانه الأول، وإلا fillMaxWidth بيقفله
                            // fill = false (Ahmed, 24 Dec): «عرض المحطات» and «احجز أونلاين» were clipped at the
                            // card edge because the two rows were laid out at their full width and the card cut
                            // what did not fit. A weighted row that need not fill takes only what is left.
                            .then(if (train.onSale) Modifier.weight(1f, fill = false) else Modifier.weight(1f))
                            .clip(RoundedCornerShape(RafeeqRadius.small))
                            .clickable { onStations() }
                            .padding(horizontal = 7.dp)
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (train.onSale) Arrangement.spacedBy(6.dp) else Arrangement.Center,
                    ) {
                        Text(
                            TransitServicesChrome.tr("المحطات والمتابعة"),
                            fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.subtleText,
                            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text("›", fontSize = 14.sp, lineHeight = RafeeqType.lineHeight(14.sp), color = p.subtleText)
                    }
                    run {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(RafeeqRadius.small))
                                .clickable { onBook() }
                                .padding(horizontal = 7.dp)
                                .heightIn(min = 40.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                painterResource(R.drawable.rf_transport_ticket),
                                contentDescription = null,
                                tint = p.brandText,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                TransitServicesChrome.tr("احجز أونلاين ↗"),
                                fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold,
                                color = p.brandText, maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** One end of the run: label, time (with «+1 يوم» when the arrival is the next day) and the station. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimeEnd(label: String, time: String, station: String, alignEnd: Boolean, plusDay: Boolean, maxWidth: androidx.compose.ui.unit.Dp) {
    val p = LocalRafeeq.current
    // Content width with a cap, no minimum. widthIn(min = 96, max = 120) plus the station's
    // fillMaxWidth made both ends measure the full 120dp whatever they held, so at 320dp the
    // middle column (weight 1f) was left 264 - 240 - 18 = 6dp and the duration and line were
    // crushed. Now a short end is short, a long station ellipsises at the cap the row can
    // afford, and the middle keeps the rest.
    Column(
        Modifier.widthIn(max = maxWidth),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        Text(label, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Normal, color = p.mutedText, maxLines = 1)
        // FlowRow, not Row: the 14sp time and «+1 يوم» together are wider than the cap at
        // 320dp (about 95dp at font scale 1.0, about 122dp at 1.3), so the plus-day wraps
        // under the time instead of overflowing or clipping. At 393dp the cap is 120dp and
        // they stay on one line at scale 1.0, as approved.
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                time, fontSize = 14.sp, lineHeight = RafeeqType.lineHeight(14.sp), fontWeight = FontWeight.ExtraBold, color = p.onCard,
                maxLines = 1, softWrap = false,
            )
            if (plusDay) {
                Text(
                    TransitServicesChrome.tr("+1 يوم"),
                    fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.brass,
                    maxLines = 1, softWrap = false,
                )
            }
        }
        Text(
            station, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Medium, color = p.subtleText,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        )
    }
}

/** The 11dp line between the two ends: a hairline bar, a ring at departure and a filled dot at arrival. */
@Composable
internal fun RunLine(ring: Color, dot: Color, bar: Color, fill: Color) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.fillMaxWidth().height(11.dp)) {
        val h = size.height
        val w = size.width
        val mid = h / 2f
        val barStroke = 3.dp.toPx()
        val inset = 5.dp.toPx()
        drawLine(bar, Offset(inset, mid), Offset(w - inset, mid), barStroke, StrokeCap.Round)
        val radius = 5.5.dp.toPx()
        val ringX = if (rtl) w - radius else radius
        val dotX = if (rtl) radius else w - radius
        drawCircle(fill, radius, Offset(ringX, mid))
        drawCircle(ring, radius - 1.5.dp.toPx(), Offset(ringX, mid), style = Stroke(width = 3.dp.toPx()))
        drawCircle(dot, radius, Offset(dotX, mid))
    }
}

// ── Return card + closing note ────────────────────────────────────────────────

/** "راجع من X لـY؟ شوف رحلات العودة" — the return leg, as one dashed card. */
@Composable
fun TrainReturnCard(fromName: String, toName: String, onGo: () -> Unit) {
    val p = LocalRafeeq.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 11.dp)
            .clip(CardShape)
            .background(p.card)
            .drawBehind {
                drawRoundRect(
                    color = p.dividerLine,
                    cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx()),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                    ),
                )
            }
            .clickable { onGo() }
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            TransitServicesChrome.tr("راجع من {to} لـ{from}؟", mapOf("to" to toName, "from" to fromName)),
            fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.subtleText,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                TransitServicesChrome.tr("شوف رحلات العودة"),
                fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.brandText,
                maxLines = 1, softWrap = false,
            )
            Text("‹", fontSize = 13.sp, lineHeight = RafeeqType.lineHeight(13.sp), color = p.brandText)
        }
    }
}

/** The line that says the list is the whole timetable for the route, not a selection of it. */
@Composable
fun TrainListNote(text: String) {
    val p = LocalRafeeq.current
    Text(
        text,
        fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
    )
}

// ── Stations screen (design 2) ────────────────────────────────────────────────

/**
 * The stops of one train, drawn as the mock's rail: a 13dp column with a 2dp line, an 11dp ring on each station,
 * the name, then arrival and departure as label/value pairs, then the stand time when there is one.
 */
@Composable
fun StationsTimeline(stops: List<TrainStop>?, loading: Boolean) {
    val p = LocalRafeeq.current
    when {
        loading -> TrainListNote(TransitServicesChrome.tr("بنجيب مواعيد المحطات من الجدول الرسمي…"))
        stops == null || stops.isEmpty() -> TrainListNote(
            TransitServicesChrome.tr("مش لاقيين مواعيد محطات القطار ده في جدول اليوم الرسمي، فمش بنعرضها."),
        )
        else -> Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 4.dp)) {
            stops.forEachIndexed { index, stop ->
                val first = index == 0
                val last = index == stops.lastIndex
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                ) {
                    Canvas(Modifier.width(13.dp).fillMaxHeight()) {
                        val cx = size.width / 2f
                        val top = if (first) 12.dp.toPx() + 5.5.dp.toPx() else 0f
                        val bottom = if (last) size.height - (12.dp.toPx() + 5.5.dp.toPx()) else size.height
                        if (bottom > top) {
                            drawLine(p.dividerLine, Offset(cx, top), Offset(cx, bottom), 2.dp.toPx())
                        }
                        val cy = 12.dp.toPx() + 5.5.dp.toPx()
                        drawCircle(p.card, 5.5.dp.toPx(), Offset(cx, cy))
                        drawCircle(p.brandText, 5.5.dp.toPx() - 1.5.dp.toPx(), Offset(cx, cy), style = Stroke(width = 3.dp.toPx()))
                    }
                    // The mock's `.stn{gap:11px}`: without it the station name sits on the ring.
                    Spacer(Modifier.width(11.dp))
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(top = 8.dp, bottom = 8.dp)
                            .then(
                                if (last) Modifier else Modifier.drawBehind {
                                    drawLine(
                                        p.dividerLine,
                                        Offset(0f, size.height),
                                        Offset(size.width, size.height),
                                        1.dp.toPx(),
                                    )
                                }
                            ),
                    ) {
                        Text(
                            stop.station?.displayName() ?: TransitServicesChrome.tr("محطة"),
                            fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.onCard,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        // First station: departure only. Last station: arrival only. In between: both. A terminus
                        // has no other side, and printing it twice was a dead line on every trip (Muse, 21 Dec).
                        Row(
                            Modifier.padding(top = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            if (!first || last) {
                                StopTimeGroup(TransitServicesChrome.tr("وصول"), stop.arriveIso?.let { designTime(it) })
                            }
                            if (!last || first) {
                                StopTimeGroup(TransitServicesChrome.tr("قيام"), stop.departIso?.let { designTime(it) })
                            }
                        }
                        if (stop.standMin > 0) {
                            Text(
                                TransitServicesChrome.tr("توقف {minutes} د", mapOf("minutes" to ltr(stop.standMin.toString()))),
                                fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StopTimeGroup(label: String, value: String?) {
    val p = LocalRafeeq.current
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        Text(label, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Medium, color = p.mutedText, maxLines = 1)
        Text(
            value ?: "—",
            fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.SemiBold, color = p.subtleText, maxLines = 1,
        )
    }
}

// ── Station sheet (design 3) ──────────────────────────────────────────────────

/**
 * The station sheet: one field, the whole catalogue, and a row per station. The title says which side is being
 * chosen, so the same sheet serves «محطة القيام» and «محطة النزول».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationSheet(
    label: String,
    current: EnrStation?,
    onPick: (EnrStation) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalRafeeq.current
    var query by rememberSaveable { mutableStateOf("") }
    // Arabic order, not the English one the catalogue happens to be stored in: «ال» is ignored when comparing, so
    // الإسكندرية files under إ and not at the top (main, 21 Dec 2026).
    val matches = remember(query) {
        EnrStations.search(query).sortedWith(compareBy { TrainsDesignLogic.arabicSortKey(it.displayName()) })
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 18.dp)) {
            Text(label, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.body, lineHeight = RafeeqType.lineHeight(15.sp), fontWeight = FontWeight.ExtraBold, color = p.onCard)
            Spacer(Modifier.height(11.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.field))
                    .background(p.card)
                    .border(1.dp, p.dividerLine, RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.field))
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(
                    painterResource(R.drawable.rf_search),
                    contentDescription = null,
                    tint = p.mutedText,
                    modifier = Modifier.size(16.dp),
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            TransitServicesChrome.tr("دوّر على محطة"),
                            fontSize = 13.sp, lineHeight = RafeeqType.lineHeight(13.sp), color = p.mutedText, maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 13.sp, lineHeight = 18.sp, color = p.onCard,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(Modifier.height(11.dp))
            if (matches.isEmpty()) {
                Text(
                    TransitServicesChrome.tr("مفيش محطة بالاسم ده في الحجز الرسمي."),
                    fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText,
                    modifier = Modifier.padding(vertical = 13.dp),
                )
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                    items(matches, key = { it.id }) { candidate ->
                        val isSelected = candidate.id == current?.id
                        Column {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { onPick(candidate) }
                                    .padding(horizontal = 2.dp)
                                    .padding(vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    candidate.displayName(),
                                    fontSize = 13.sp, lineHeight = RafeeqType.lineHeight(13.sp),
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) p.brandText else p.onCard,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                // Fixed Latin column (P3, 22 Dec): the English name
                                // starts at the same edge on every row instead of
                                // trailing each Arabic name at a different width,
                                // and a long one ellipsises inside its column.
                                Box(
                                    Modifier.width(112.dp),
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    Text(
                                        ltr(candidate.en),
                                        fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            // Inset to the row's text edge (P3, 22 Dec): the row
                            // pads 2dp, so the hairline does too instead of
                            // running past the names to the sheet edge.
                            Box(
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = 2.dp)
                                    .height(1.dp)
                                    .background(p.dividerLine)
                            )
                        }
                    }
                }
            }
            // The navigation bar sits over the sheet's bottom edge; the last station must scroll clear of it.
            Spacer(Modifier.height(120.dp))
        }
    }
}

// ── Filter sheet (design 4) ──────────────────────────────────────────────────

/**
 * The filter sheet: a part of the day or an exact time, «المتاح بس», and the sort that was already on the screen.
 * Everything applies live; the button is how the sheet closes.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DesignFilterSheet(
    dayLabel: String,
    dayPart: DayPart?,
    afterMinutes: Int?,
    availableOnly: Boolean,
    sort: TrainSort,
    // A sort the board cannot honour is not offered: «الأرخص» with no fare anywhere and «الأسرع» with no
    // duration anywhere are promises the data cannot keep (Muse, 21 Dec).
    canSortByPrice: Boolean,
    canSortBySpeed: Boolean,
    // Available-only remains operable even when the source returns zero or unknown availability.
    canFilterAvailability: Boolean,
    resultCount: Int,
    onDayPart: (DayPart?) -> Unit,
    onAfter: (Int?) -> Unit,
    onAvailable: (Boolean) -> Unit,
    onSort: (TrainSort) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalRafeeq.current
    var exactTime by rememberSaveable { mutableStateOf(afterMinutes != null) }
    val activeFilters = TrainsDesignLogic.activeFilters(dayPart, afterMinutes, availableOnly)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
                // The sheet draws to the bottom edge, and the system navigation bar sat on top of «اعرض
                // الرحلات» (main, 21 Dec 2026 — shot 73). The inset is the bar's own height.
                .navigationBarsPadding(),
        ) {
            Text(
                TransitServicesChrome.tr("فلترة الرحلات"),
                fontSize = eg.rafeeq.app.ui.theme.RafeeqType.body, lineHeight = RafeeqType.lineHeight(15.sp), fontWeight = FontWeight.ExtraBold, color = p.onCard,
            )
            Spacer(Modifier.height(12.dp))
            Text(dayLabel, fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText)
            Spacer(Modifier.height(12.dp))
            SheetHeading(TransitServicesChrome.tr("وقت القيام"))
            // The mock's two rows of three, wrapping instead of squeezing (lane B, 22 Dec): three
            // weighted chips at 320dp in English left «Afternoon» ellipsised inside its chip. An 88dp
            // floor keeps the grid even where it fits and lets the last chip wrap where it does not.
            val anyTime = dayPart == null && afterMinutes == null
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SheetChip(TransitServicesChrome.tr("أي وقت"), anyTime, Modifier.widthIn(min = 88.dp)) {
                    onDayPart(null); onAfter(null); exactTime = false
                }
                SheetChip(TransitServicesChrome.tr("فجرًا"), dayPart?.key == "fajr", Modifier.widthIn(min = 88.dp)) {
                    onDayPart(DAY_PARTS[0]); onAfter(null); exactTime = false
                }
                SheetChip(TransitServicesChrome.tr("صباحًا"), dayPart?.key == "morning", Modifier.widthIn(min = 88.dp)) {
                    onDayPart(DAY_PARTS[1]); onAfter(null); exactTime = false
                }
                SheetChip(TransitServicesChrome.tr("بعد الظهر"), dayPart?.key == "afternoon", Modifier.widthIn(min = 88.dp)) {
                    onDayPart(DAY_PARTS[2]); onAfter(null); exactTime = false
                }
                SheetChip(TransitServicesChrome.tr("مساءً"), dayPart?.key == "evening", Modifier.widthIn(min = 88.dp)) {
                    onDayPart(DAY_PARTS[3]); onAfter(null); exactTime = false
                }
                SheetChip(TransitServicesChrome.tr("اختار وقت"), afterMinutes != null, Modifier.widthIn(min = 88.dp)) {
                    exactTime = !exactTime
                    if (!exactTime) onAfter(null)
                }
            }
            if (exactTime) {
                Spacer(Modifier.height(12.dp))
                val initial = afterMinutes ?: 480
                val time = androidx.compose.material3.rememberTimePickerState(
                    initialHour = initial / 60, initialMinute = initial % 60, is24Hour = true,
                )
                androidx.compose.material3.TimePicker(state = time)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetButton(
                        TransitServicesChrome.tr("اختار الوقت"), Modifier.weight(1f), filled = true,
                    ) {
                        onAfter(time.hour * 60 + time.minute)
                        onDayPart(null)
                        exactTime = false
                    }
                    SheetButton(
                        TransitServicesChrome.tr("امسح الوقت"), Modifier.weight(1f), filled = false,
                    ) {
                        onAfter(null)
                        exactTime = false
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // The availability switch, and the sort that was on this screen before the design and stays.
            if (canFilterAvailability) Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    TransitServicesChrome.tr("المتاح بس"),
                    fontSize = 13.sp, lineHeight = RafeeqType.lineHeight(13.sp), fontWeight = FontWeight.SemiBold, color = p.onCard,
                )
                DesignSwitch(availableOnly) { onAvailable(it) }
            }
            if (canSortBySpeed || canSortByPrice) {
                Spacer(Modifier.height(12.dp))
                SheetHeading(TransitServicesChrome.tr("الترتيب"))
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetChip(TransitServicesChrome.tr("الأقرب في المغادرة"), sort == TrainSort.NEAREST) {
                    onSort(TrainSort.NEAREST)
                }
                if (canSortBySpeed) {
                    SheetChip(TransitServicesChrome.tr("الأسرع"), sort == TrainSort.FASTEST) {
                        onSort(TrainSort.FASTEST)
                    }
                }
                if (canSortByPrice) {
                    SheetChip(TransitServicesChrome.tr("الأرخص"), sort == TrainSort.CHEAPEST) {
                        onSort(TrainSort.CHEAPEST)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (activeFilters > 0) {
                    SheetButton(TransitServicesChrome.tr("مسح الكل"), Modifier.weight(1f), filled = false, onClick = onClearAll)
                }
                // The sheet's one primary action is the kit action (50, radius 13, padding 16), not a
                // field-radius box of its own (lane B, 22 Dec).
                eg.rafeeq.app.ui.kit.RfAction(
                    TransitServicesChrome.tr("اعرض الرحلات ({count})", mapOf("count" to ltr(resultCount.toString()))),
                    onClick = onDismiss,
                    modifier = Modifier.weight(if (activeFilters > 0) 1.4f else 1f),
                    family = eg.rafeeq.app.ui.kit.RfActionFamily.Primary,
                )
            }
        }
    }
}

/** One group heading inside the filter sheet, so the sheet reads as groups instead of one pile (Muse, 21 Dec). */
@Composable
private fun SheetHeading(text: String) {
    val p = LocalRafeeq.current
    Text(
        text,
        fontSize = eg.rafeeq.app.ui.theme.RafeeqType.caption, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.mutedText,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
internal fun SheetChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    // A chip is a state of the one button (Muse, 22 Dec): 48dp floor and radius 13 from the kit, never 36/11.
    eg.rafeeq.app.ui.kit.RfAction(text, onClick, modifier, family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary, small = true, chip = true, selected = selected)

@Composable
private fun SheetButton(text: String, modifier: Modifier = Modifier, filled: Boolean, onClick: () -> Unit) =
    // A sheet action is the kit action at the small size (48, radius 13, padding 12), never a 44dp
    // field-radius box under the touch floor (lane B, 22 Dec).
    eg.rafeeq.app.ui.kit.RfAction(
        text, onClick, modifier,
        family = if (filled) eg.rafeeq.app.ui.kit.RfActionFamily.Primary else eg.rafeeq.app.ui.kit.RfActionFamily.Secondary,
        small = true,
    )

/** The mock's 40×24 switch: brand when on, hairline when off, and the knob at the start side when it is on. */
@Composable
internal fun DesignSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalRafeeq.current
    // The track keeps the mock's 40x24, the target around it is 48 (lane B, 22 Dec): a 24dp-tall tap
    // target is under the floor wherever this switch sits, metro included.
    Box(
        Modifier
            .size(48.dp)
            .toggleable(value = checked, role = Role.Switch) { onChange(it) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(40.dp, 24.dp)
                .clip(CircleShape)
                .background(if (checked) p.brand else p.dividerLine),
        ) {
            Box(
                Modifier
                    .align(if (checked) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(3.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(p.paper),
            )
        }
    }
}
