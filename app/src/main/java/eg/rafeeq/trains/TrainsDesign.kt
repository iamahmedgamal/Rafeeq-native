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

    /**
     * Seats the reply counted for this train, or null. A zero total is not printed as «0 مقعد متاح» on a train
     * that is on sale: the count is ENR's, and a zero on sale means the reading is not this train's answer.
     */
    fun seatsText(train: Train, selectedClass: String): String? {
        val rows = classesForFilter(train.classes, selectedClass)
        val seats = rows.sumOf { it.seatsRemaining }
        return if (seats > 0) TransitServicesChrome.tr("{count} مقعد متاح", mapOf("count" to ltr(seats.toString()))) else null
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
    val dep = runCatching { java.time.OffsetDateTime.parse(train.departIso).toLocalDate() }.getOrNull()
    val arr = runCatching { java.time.OffsetDateTime.parse(train.arriveIso).toLocalDate() }.getOrNull()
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

// ── Icons the mock draws ──────────────────────────────────────────────────────

/** The three-line filter glyph (the mock's svg), drawn so it inherits the row's colour. */
@Composable
internal fun FilterGlyph(color: Color, sizeDp: Int = 15) {
    Canvas(Modifier.size(sizeDp.dp)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = 1.8.dp.toPx()
        drawLine(color, Offset(w * 0.12f, h * 0.25f), Offset(w * 0.88f, h * 0.25f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.25f, h * 0.5f), Offset(w * 0.75f, h * 0.5f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.4f, h * 0.75f), Offset(w * 0.6f, h * 0.75f), stroke, StrokeCap.Round)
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
) {
    val p = LocalRafeeq.current
    Column(Modifier.padding(horizontal = 15.dp).padding(top = 4.dp)) {
        DesignCard {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 13.dp).padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onPickFrom != null) StationCaret(p.subtleText)
                    Text(
                        fromName,
                        fontSize = 14.sp, lineHeight = RafeeqType.lineHeight(14.sp), fontWeight = FontWeight.ExtraBold,
                        color = p.onCard, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(RafeeqRadius.small))
                            .then(if (onPickFrom != null) Modifier.clickable { onPickFrom() } else Modifier)
                            .padding(vertical = 2.dp),
                    )
                    Text("←", fontSize = 13.sp, lineHeight = RafeeqType.lineHeight(13.sp), color = p.brandText)
                    Text(
                        toName,
                        fontSize = 14.sp, lineHeight = RafeeqType.lineHeight(14.sp), fontWeight = FontWeight.ExtraBold,
                        color = p.onCard, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(RafeeqRadius.small))
                            .then(if (onPickTo != null) Modifier.clickable { onPickTo() } else Modifier)
                            .padding(vertical = 2.dp),
                    )
                    if (onPickTo != null) StationCaret(p.subtleText)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.dividerLine))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 13.dp).padding(top = 8.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(
                        painterResource(if (calendarIcon) R.drawable.lucide_calendar else R.drawable.lucide_clock),
                        contentDescription = null,
                        tint = p.mutedText,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        nextLine,
                        fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.SemiBold,
                        color = p.subtleText, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (onPickDate != null) {
                        Icon(
                            painterResource(R.drawable.lucide_calendar),
                            contentDescription = TransitServicesChrome.tr("اختار اليوم"),
                            tint = p.brandText,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .clickable { onPickDate() }
                                .padding(2.dp),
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
 * the board for that day through the same route the card owns, and the badge states how many filters are on.
 */
@Composable
fun TrainDayChips(
    date: LocalDate,
    today: LocalDate,
    filterCount: Int,
    onPickDay: (LocalDate) -> Unit,
    onFilter: () -> Unit,
) {
    val p = LocalRafeeq.current
    val selected = TrainsDesignLogic.dayOffset(date, today)
    val days = listOf(
        TransitServicesChrome.tr("النهاردة") to today,
        TransitServicesChrome.tr("بكرة") to today.plusDays(1),
        TransitServicesChrome.tr("بعد بكرة") to today.plusDays(2),
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 15.dp).padding(top = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        days.forEachIndexed { index, (label, day) ->
            val on = selected == index
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.field))
                    .background(if (on) p.brand else p.card)
                    .border(1.dp, if (on) p.brand else p.dividerLine, RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.field))
                    .clickable { onPickDay(day) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp),
                    fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (on) p.paper else p.mutedText,
                    maxLines = 1,
                )
            }
        }
        // The filter chip states how many filters are on, in brass, the way the mock draws it.
        Row(
            Modifier
                .height(36.dp)
                .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.field))
                .background(p.card)
                .border(1.dp, p.dividerLine, RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.field))
                .clickable { onFilter() }
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterGlyph(p.subtleText)
            Text(
                TransitServicesChrome.tr("فلترة"),
                fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.subtleText, maxLines = 1,
            )
            // The count appears only when there is one: a brass «0» was the loudest thing on the row and said
            // nothing (Muse, 21 Dec).
            if (filterCount > 0) {
                Box(
                    Modifier
                        .heightIn(min = 16.dp)
                        .clip(RoundedCornerShape(RafeeqRadius.small))
                        .background(p.brass)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        ltr(filterCount.toString()),
                        fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF1A1200), maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * "قطار واحد · 22 ديسمبر": what the list holds and which day it holds it for, on one line. The line is also the
 * way to any other day (main, 21 Dec 2026): tapping it opens the date picker, so the three day chips stay the
 * quick path and a date outside them is still reachable. The line itself does not change.
 */
@Composable
fun TrainCountRow(count: Int, date: LocalDate, onClick: (() -> Unit)? = null) {
    val p = LocalRafeeq.current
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
    Text(
        "$trains · $day",
        fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Medium,
        color = p.mutedText,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 15.dp)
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
) {
    val p = LocalRafeeq.current
    val shown = TrainsDesignLogic.shownClass(train, selectedClass)
    // The class from the reply, and the train type beside it when the source published one.
    val classLabel = listOfNotNull(
        shown?.let { EnrStations.classAr(it) },
        train.typeAr?.takeIf { it.isNotBlank() },
    ).distinct().joinToString(" · ").takeIf { it.isNotBlank() }
    val price = if (train.onSale) TrainsDesignLogic.priceText(train, selectedClass) else null
    val seats = if (train.onSale) TrainsDesignLogic.seatsText(train, selectedClass) else null
    val stationCount = TrainsDesignLogic.stationsCountText(stops)
    val nextDay = designNextDay(train)

    Column(Modifier.padding(horizontal = 15.dp).padding(vertical = 6.dp)) {
        DesignCard {
            Column {
                // Header: «قطار 80» then the class the booking reply named.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 13.dp).padding(top = 11.dp),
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
                            fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold,
                            color = p.mutedText, maxLines = 1,
                        )
                    }
                    if (!classLabel.isNullOrBlank()) {
                        Text(
                            TransitServicesChrome.tr(classLabel),
                            fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.SemiBold,
                            color = p.subtleText, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // The run: departure at the start, arrival at the end, duration and the line between them.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 13.dp).padding(top = 9.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    TimeEnd(
                        label = TransitServicesChrome.tr("قيام"),
                        time = designTime(train.departIso),
                        station = train.from.displayName(),
                        alignEnd = false,
                        plusDay = false,
                    )
                    Column(
                        Modifier.weight(1f).padding(top = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            designDuration(train.durationMin),
                            fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText, maxLines = 1,
                        )
                        Spacer(Modifier.height(4.dp))
                        RunLine(ring = p.brandText, dot = p.brandText, bar = p.dividerLine, fill = p.card)
                        if (stationCount != null) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                stationCount,
                                fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText,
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
                    )
                }
                // The fare: a chip when the reply carried one, and the seats beside it.
                if (price != null || seats != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 13.dp).padding(top = 9.dp),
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
                                    fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.ExtraBold,
                                    color = p.brandText, maxLines = 1,
                                )
                            }
                        }
                        if (seats != null) {
                            Text(
                                seats,
                                fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Medium,
                                color = p.mutedText, maxLines = 1,
                            )
                        }
                    }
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
                            .then(if (train.onSale) Modifier else Modifier.weight(1f))
                            .clip(RoundedCornerShape(RafeeqRadius.small))
                            .clickable { onStations() }
                            .padding(horizontal = 7.dp)
                            .heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (train.onSale) Arrangement.spacedBy(6.dp) else Arrangement.Center,
                    ) {
                        Text(
                            TransitServicesChrome.tr("عرض المحطات"),
                            fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.subtleText,
                            maxLines = 1,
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
                                painterResource(R.drawable.lucide_ticket),
                                contentDescription = null,
                                tint = p.brandText,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                TransitServicesChrome.tr("احجز أونلاين ↗"),
                                fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold,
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
@Composable
internal fun TimeEnd(label: String, time: String, station: String, alignEnd: Boolean, plusDay: Boolean) {
    val p = LocalRafeeq.current
    // 110dp was fixed: at 320dp width, or with the font scaled up, the station name was
    // clipped and could not borrow a pixel from the middle column. It now flexes inside
    // 96..120dp, and the middle column (weight 1f) absorbs the rest.
    Column(
        Modifier.widthIn(min = 96.dp, max = 120.dp),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        Text(label, fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Normal, color = p.mutedText, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                time, fontSize = 14.sp, lineHeight = RafeeqType.lineHeight(14.sp), fontWeight = FontWeight.ExtraBold, color = p.onCard,
                maxLines = 1, softWrap = false,
            )
            if (plusDay) {
                Text(
                    TransitServicesChrome.tr("+1 يوم"),
                    fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.brass,
                    maxLines = 1, softWrap = false,
                )
            }
        }
        Text(
            station, fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Medium, color = p.subtleText,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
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
            .padding(horizontal = 15.dp)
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
            fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.subtleText,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                TransitServicesChrome.tr("شوف رحلات العودة"),
                fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.brandText,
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
        fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp).padding(top = 10.dp),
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
        else -> Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp).padding(top = 4.dp)) {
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
                            fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.onCard,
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
                                fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText,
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
        Text(label, fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Medium, color = p.mutedText, maxLines = 1)
        Text(
            value ?: "—",
            fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.SemiBold, color = p.subtleText, maxLines = 1,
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
        Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp).padding(bottom = 18.dp)) {
            Text(label, fontSize = 15.sp, lineHeight = RafeeqType.lineHeight(15.sp), fontWeight = FontWeight.ExtraBold, color = p.onCard)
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
                    painterResource(R.drawable.lucide_search),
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
                    fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText,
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
                                Text(
                                    ltr(candidate.en),
                                    fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText, maxLines = 1,
                                )
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(p.dividerLine))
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
    // «المتاح بس» is a switch only when the board carries seat counts at all; otherwise it is a control with no
    // effect (Muse, 21 Dec).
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
                .padding(horizontal = 15.dp)
                .padding(bottom = 18.dp)
                // The sheet draws to the bottom edge, and the system navigation bar sat on top of «اعرض
                // الرحلات» (main, 21 Dec 2026 — shot 73). The inset is the bar's own height.
                .navigationBarsPadding(),
        ) {
            Text(
                TransitServicesChrome.tr("فلترة الرحلات"),
                fontSize = 15.sp, lineHeight = RafeeqType.lineHeight(15.sp), fontWeight = FontWeight.ExtraBold, color = p.onCard,
            )
            Spacer(Modifier.height(11.dp))
            Text(dayLabel, fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), color = p.mutedText)
            Spacer(Modifier.height(11.dp))
            SheetHeading(TransitServicesChrome.tr("وقت القيام"))
            // Two rows of three, the way the mock lays the time chips out.
            val anyTime = dayPart == null && afterMinutes == null
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                SheetChip(TransitServicesChrome.tr("أي وقت"), anyTime, Modifier.weight(1f)) {
                    onDayPart(null); onAfter(null); exactTime = false
                }
                SheetChip(TransitServicesChrome.tr("فجرًا"), dayPart?.key == "fajr", Modifier.weight(1f)) {
                    onDayPart(DAY_PARTS[0]); onAfter(null); exactTime = false
                }
                SheetChip(TransitServicesChrome.tr("صباحًا"), dayPart?.key == "morning", Modifier.weight(1f)) {
                    onDayPart(DAY_PARTS[1]); onAfter(null); exactTime = false
                }
            }
            Spacer(Modifier.height(7.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                SheetChip(TransitServicesChrome.tr("بعد الظهر"), dayPart?.key == "afternoon", Modifier.weight(1f)) {
                    onDayPart(DAY_PARTS[2]); onAfter(null); exactTime = false
                }
                SheetChip(TransitServicesChrome.tr("مساءً"), dayPart?.key == "evening", Modifier.weight(1f)) {
                    onDayPart(DAY_PARTS[3]); onAfter(null); exactTime = false
                }
                SheetChip(TransitServicesChrome.tr("اختار وقت"), afterMinutes != null, Modifier.weight(1f)) {
                    exactTime = !exactTime
                    if (!exactTime) onAfter(null)
                }
            }
            if (exactTime) {
                Spacer(Modifier.height(11.dp))
                val initial = afterMinutes ?: 480
                val time = androidx.compose.material3.rememberTimePickerState(
                    initialHour = initial / 60, initialMinute = initial % 60, is24Hour = true,
                )
                androidx.compose.material3.TimePicker(state = time)
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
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
            Spacer(Modifier.height(11.dp))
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
                Spacer(Modifier.height(11.dp))
                SheetHeading(TransitServicesChrome.tr("الترتيب"))
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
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
            Spacer(Modifier.height(11.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (activeFilters > 0) {
                    SheetButton(TransitServicesChrome.tr("مسح الكل"), Modifier.weight(1f), filled = false, onClick = onClearAll)
                }
                Box(
                    Modifier
                        .weight(if (activeFilters > 0) 1.4f else 1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.field))
                        .background(p.brand)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        TransitServicesChrome.tr("اعرض الرحلات ({count})", mapOf("count" to ltr(resultCount.toString()))),
                        fontSize = 13.sp, lineHeight = RafeeqType.lineHeight(13.sp), fontWeight = FontWeight.Bold, color = p.paper,
                    )
                }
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
        fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold, color = p.mutedText,
        modifier = Modifier.padding(bottom = 7.dp),
    )
}

@Composable
internal fun SheetChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) =
    // A chip is a state of the one button (Muse, 22 Dec): 48dp floor and radius 13 from the kit, never 36/11.
    eg.rafeeq.app.ui.kit.RfAction(text, onClick, modifier, family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary, small = true, chip = true, selected = selected)

@Composable
private fun SheetButton(text: String, modifier: Modifier = Modifier, filled: Boolean, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.field))
            .background(if (filled) p.brand else p.card)
            .border(1.dp, if (filled) p.brand else p.dividerLine, RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.field))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 12.sp, lineHeight = RafeeqType.lineHeight(12.sp), fontWeight = FontWeight.Bold,
            color = if (filled) p.paper else p.subtleText, maxLines = 1,
        )
    }
}

/** The mock's 40×24 switch: brand when on, hairline when off, and the knob at the start side when it is on. */
@Composable
internal fun DesignSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalRafeeq.current
    Box(
        Modifier
            .size(40.dp, 24.dp)
            .clip(CircleShape)
            .background(if (checked) p.brand else p.dividerLine)
            .clickable { onChange(!checked) },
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
