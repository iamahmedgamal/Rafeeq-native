package eg.rafeeq.app.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.mutedText
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * «الأفق» (Horizon), the redesign Jimmy picked on 30 Dec 2026 (design-concepts-2026-12-30, direction 1).
 *
 * One shared vocabulary for every screen: a photograph of Egypt behind the screen's one hero, a curve that shows
 * where the day (or a task) stands, round-square icon tiles instead of bordered cards, and quiet surfaces with no
 * hairlines in the dark. Green stays the action colour and gold stays Pro and achievements only. Every colour here
 * is a role of the existing palette, so the light and dark themes and the other palettes still work.
 */
object Hz {
    /** The page. */
    val bg: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
    /** A raised surface: the search field, list cards. */
    val surface: Color @Composable @ReadOnlyComposable get() = LocalRafeeq.current.cardSurface
    /** A second step up: icon tiles, chips, the track of a gauge. */
    val surface2: Color @Composable @ReadOnlyComposable get() {
        val p = LocalRafeeq.current
        return if (LocalIsDark.current) lerp(p.cardSurface, p.mint, 0.07f) else lerp(p.paper, p.mint, 0.22f)
    }
    val line: Color @Composable @ReadOnlyComposable get() {
        val p = LocalRafeeq.current
        return if (LocalIsDark.current) lerp(p.cardSurface, p.mint, 0.13f) else p.line
    }
    val ink: Color @Composable @ReadOnlyComposable get() = if (LocalIsDark.current) Color.White else LocalRafeeq.current.nile
    val muted: Color @Composable @ReadOnlyComposable get() = LocalRafeeq.current.mutedText
    /** The action colour: filled buttons, the progress of a curve, the selected tile. */
    val accent: Color @Composable @ReadOnlyComposable get() = if (LocalIsDark.current) LocalRafeeq.current.mint else LocalRafeeq.current.brand
    val onAccent: Color @Composable @ReadOnlyComposable get() = if (LocalIsDark.current) LocalRafeeq.current.night else Color.White
    /** The icon ink on a tile. */
    val iconInk: Color @Composable @ReadOnlyComposable get() = if (LocalIsDark.current) LocalRafeeq.current.mint else LocalRafeeq.current.brand
    val gold: Color @Composable @ReadOnlyComposable get() = LocalRafeeq.current.brass

    val tileRadius = eg.rafeeq.app.ui.theme.RafeeqRadius.card
    val cardRadius = eg.rafeeq.app.ui.theme.RafeeqRadius.card
    val fieldRadius = eg.rafeeq.app.ui.theme.RafeeqRadius.card
    val tile = 56.dp
}

/**
 * The photograph the dashboard picked for the prayer card (the same stored choice the widget draws), cropped to fill.
 * A dashboard upload is decoded on IO and downsampled; a preset is a packaged drawable.
 */
@Composable
fun BoxScope.HorizonPhoto(preset: Int? = null) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val stored = eg.rafeeq.app.widget.PrayerCardBackground.stored(context)
    val storedPreset = eg.rafeeq.app.widget.PrayerCardBackground.presetDrawable(stored)
    val file = if (preset == null && stored.startsWith("file:")) stored.removePrefix("file:") else ""
    val bitmap = androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file) {
        value = if (file.isEmpty()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(file, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 1200) sample *= 2
                android.graphics.BitmapFactory.decodeFile(file, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }.value
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter, modifier = Modifier.matchParentSize())
    } else {
        val res = preset ?: storedPreset ?: R.drawable.prayer_bg_sultan_rifai
        // The Al-Azhar night frame is darker than the other three; the same lift the old card gave it.
        val lift = if (res == R.drawable.al_azhar_night) androidx.compose.ui.graphics.ColorFilter.colorMatrix(
            androidx.compose.ui.graphics.ColorMatrix().apply {
                setToScale(1.65f, 1.65f, 1.65f, 1f); this[0, 4] = 18f; this[1, 4] = 18f; this[2, 4] = 18f
            }) else null
        Image(painter = painterResource(res), contentDescription = null, contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter, colorFilter = lift, modifier = Modifier.matchParentSize())
    }
}

/**
 * The scrim that lets white text sit on a photograph and fades the photograph into [into] at its foot, so the hero
 * has no bottom edge in the dark theme. [top] darkens the sky behind the header.
 */
@Composable
fun BoxScope.HorizonScrim(into: Color, top: Color = into) {
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(
        0f to top.copy(alpha = 0.62f), 0.20f to top.copy(alpha = 0.18f), 0.45f to Color.Black.copy(alpha = 0.06f),
        0.72f to into.copy(alpha = 0.62f), 0.92f to into.copy(alpha = 0.96f), 1f to into,
    )))
}

/** A point on [DayArc]: where it sits along the day (0..1), its name, and whether it has passed or is next. */
data class ArcPoint(val label: String, val at: Float, val passed: Boolean, val next: Boolean)

/**
 * The sun's path across the day: a half-sine from the day's first prayer to its last, filled up to [now], with one
 * dot per prayer and the next one glowing. The day runs in reading order (from the right in Arabic).
 * Drawn on a photograph, so its colours are fixed light inks.
 */
@Composable
fun DayArc(points: List<ArcPoint>, now: Float, modifier: Modifier = Modifier, description: String? = null,
           track: Color = Color.White.copy(alpha = 0.30f), fill: Color = LocalRafeeq.current.brandLight,
           labelInk: Color = Color.White.copy(alpha = 0.78f), nextInk: Color = Color.White) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(modifier.fillMaxWidth().then(if (description != null) Modifier.clearAndSetSemantics { contentDescription = description } else Modifier)) {
        Canvas(Modifier.fillMaxWidth().height(58.dp)) {
            val pad = 0f
            val w = size.width - pad * 2
            val base = size.height - 8.dp.toPx()
            val rise = size.height - 22.dp.toPx()
            fun x(t: Float) = if (rtl) pad + w * (1f - t) else pad + w * t
            fun y(t: Float) = base - rise * sin(PI * t).toFloat()
            fun curve(from: Float, to: Float): Path = Path().apply {
                val steps = 48
                for (i in 0..steps) {
                    val t = from + (to - from) * i / steps
                    if (i == 0) moveTo(x(t), y(t)) else lineTo(x(t), y(t))
                }
            }
            // The horizon itself, a dotted rule the curve rises from.
            drawLine(track.copy(alpha = track.alpha * 0.7f), Offset(pad, base), Offset(pad + w, base), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx())))
            drawPath(curve(0f, 1f), track, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            val n = now.coerceIn(0f, 1f)
            if (n > 0f) drawPath(curve(0f, n), fill, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            points.forEach { pt ->
                val c = Offset(x(pt.at), y(pt.at))
                when {
                    pt.next -> {
                        drawCircle(nextInk.copy(alpha = 0.22f), 11.dp.toPx(), c)
                        drawCircle(nextInk, 6.dp.toPx(), c)
                        drawCircle(fill, 3.dp.toPx(), c)
                    }
                    pt.passed -> drawCircle(fill, 4.5f.dp.toPx(), c)
                    else -> {
                        drawCircle(Color.Black.copy(alpha = 0.35f), 4.5f.dp.toPx(), c)
                        drawCircle(track.copy(alpha = 0.9f), 4.5f.dp.toPx(), c, style = Stroke(1.5f.dp.toPx()))
                    }
                }
            }
        }
        // Labels under their dots: each takes an equal slice and centres in it, which is close to the dot because
        // the five prayers spread across the day; the exact x would collide at 320dp for Maghrib and Isha.
        // When five names cannot each have room (a narrow phone, a large text size) only the next prayer is named;
        // the dots still mark the others, and the description reads all of them.
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
        val tight = points.isNotEmpty() && (width - 40f) / points.size < 62f * fontScale
        Row(Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Text(if (tight && !pt.next) "" else pt.label, Modifier.weight(1f), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    fontWeight = if (pt.next) FontWeight.Bold else FontWeight.Medium,
                    color = if (pt.next) nextInk else labelInk, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * A half-circle gauge: the track, the part done, and optional step dots. The content sits in the bowl.
 * Used for the next prayer's countdown, a paper checklist and a month's budget.
 */
@Composable
fun HorizonGauge(fraction: Float, modifier: Modifier = Modifier, steps: Int = 0, doneSteps: Int = 0,
                 track: Color = Hz.surface2, fill: Color = Hz.accent, height: Dp = 132.dp, stroke: Dp = 10.dp,
                 description: String? = null, content: @Composable () -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // One quiet moment (31 Dec): the first time a gauge is shown its fill runs up from empty to where it is, once.
    // A later change moves straight there. Off when the person asked the phone for less motion, and in previews.
    val still = rememberSystemReducedMotion() || androidx.compose.ui.platform.LocalInspectionMode.current
    val grow = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (still) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (grow.value < 1f) grow.animateTo(1f, androidx.compose.animation.core.tween(720, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    Box(modifier.fillMaxWidth().height(height).then(if (description != null) Modifier.semantics(mergeDescendants = true) { contentDescription = description } else Modifier),
        contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.matchParentSize()) {
            val sw = stroke.toPx()
            val r = minOf(size.width / 2f - sw, size.height - sw)
            val center = Offset(size.width / 2f, size.height - sw / 2f)
            val topLeft = Offset(center.x - r, center.y - r)
            val arcSize = Size(r * 2, r * 2)
            drawArc(track, 180f, 180f, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
            val f = fraction.coerceIn(0f, 1f) * grow.value
            // Progress runs in reading order: from the right in Arabic.
            if (f > 0f) {
                if (rtl) drawArc(fill, 0f, -180f * f, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
                else drawArc(fill, 180f, 180f * f, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
            }
            if (steps > 1) for (i in 0 until steps) {
                val t = i / (steps - 1f)
                val deg = if (rtl) 180.0 * t else 180.0 * (1 - t)
                val a = deg * PI / 180.0
                val c = Offset(center.x + (r * cos(a)).toFloat(), center.y - (r * sin(a)).toFloat())
                val done = i < doneSteps
                drawCircle(if (done) fill else bgDot(track), sw * 0.85f, c)
                drawCircle(if (done) Color.White.copy(alpha = 0.9f) else fill.copy(alpha = 0.55f), sw * 0.32f, c)
            }
        }
        Column(Modifier.padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

private fun bgDot(track: Color) = lerp(track, Color.Black, 0.25f)

/**
 * A section door: a round-square tile with the section's icon and its name under it. No card around it; the tile
 * itself is the target, and the label is part of it.
 */
@Composable
fun HorizonIconTile(icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                    tint: Color = Hz.iconInk, fill: Color = Hz.surface2, selected: Boolean = false) {
    Column(modifier.clip(RoundedCornerShape(Hz.tileRadius)).clickable(role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) {}.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(Hz.tile).clip(RoundedCornerShape(Hz.tileRadius))
            .background(if (selected) Hz.accent else fill), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = if (selected) Hz.onAccent else tint, modifier = Modifier.size(24.dp))
        }
        Text(label, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            fontWeight = FontWeight.SemiBold, color = Hz.ink, textAlign = TextAlign.Center, maxLines = 2,
            minLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A Horizon list card: one quiet surface, no border in the dark, a hairline in the light. */
fun Modifier.horizonCard(surface: Color, line: Color, dark: Boolean, radius: Dp = Hz.cardRadius): Modifier {
    val shape = RoundedCornerShape(radius)
    // The same edge RfCard draws, so Horizon surfaces and the app's cards read as one material: in the dark a top
    // edge that catches a little light, in the light the hairline.
    return this.clip(shape).background(surface).then(
        if (dark) Modifier.border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.11f), line)), shape)
        else Modifier.border(1.dp, line, shape))
}

/** [horizonCard] with the theme's own colours. */
@Composable
fun Modifier.horizonCard(radius: Dp = Hz.cardRadius): Modifier = horizonCard(Hz.surface, Hz.line, LocalIsDark.current, radius)

/** The heading over a Horizon section: the title on the reading edge, an optional action on the other. */
@Composable
fun HorizonSectionTitle(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = Hz.ink)
        if (action != null && onAction != null) Text(action,
            Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onAction).padding(horizontal = 10.dp, vertical = 6.dp),
            fontSize = RafeeqType.label, lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.SemiBold, color = Hz.accent)
    }
}

/** A small gold Pro badge: gold is Pro's colour and nothing else's. */
@Composable
fun HorizonProBadge(modifier: Modifier = Modifier, text: String = "Pro") {
    Text(text, modifier.clip(RoundedCornerShape(50)).background(Hz.gold).padding(horizontal = 10.dp, vertical = 2.dp),
        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold,
        color = Color(0xFF3A2A05))
}

/**
 * A ticket: one surface with a round notch cut into each side where the header meets the body, and a dashed tear
 * line between them. The notch follows the header's measured height, so a header that wraps keeps the cut in place.
 */
@Composable
fun HorizonTicket(modifier: Modifier = Modifier, header: @Composable () -> Unit, body: @Composable () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    var cut by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val notch = with(density) { 10.dp.toPx() }
    val radius = with(density) { Hz.cardRadius.toPx() }
    val shape = androidx.compose.runtime.remember(cut, notch, radius) { TicketShape(cut, notch, radius) }
    val dark = LocalIsDark.current
    val line = Hz.line
    Column(modifier.fillMaxWidth().clip(shape).background(Hz.surface)
        .border(1.dp, if (dark) Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.11f), line)) else androidx.compose.ui.graphics.SolidColor(line), shape)) {
        Box(Modifier.fillMaxWidth().androidxOnSize { cut = it }.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 12.dp)) { header() }
        Canvas(Modifier.fillMaxWidth().height(1.dp).padding(horizontal = 22.dp)) {
            drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), size.height,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
        }
        Box(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 16.dp)) { body() }
    }
}

private fun Modifier.androidxOnSize(onHeight: (Float) -> Unit): Modifier =
    this.then(Modifier.onSizeChanged { onHeight(it.height.toFloat()) })

private class TicketShape(private val cut: Float, private val notch: Float, private val radius: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val outer = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, androidx.compose.ui.geometry.CornerRadius(radius))) }
        if (cut <= 0f) return androidx.compose.ui.graphics.Outline.Generic(outer)
        val holes = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(Offset(0f, cut), notch))
            addOval(androidx.compose.ui.geometry.Rect(Offset(size.width, cut), notch))
        }
        return androidx.compose.ui.graphics.Outline.Generic(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, outer, holes))
    }
}

/** The way between two times on a ticket: a dotted rail with the vehicle riding it and the duration under it. */
@Composable
fun HorizonRail(icon: Int, caption: String?, modifier: Modifier = Modifier) {
    val ink = Hz.accent
    val line = Hz.line
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().height(2.dp)) {
                drawLine(line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height,
                    cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx())))
                drawCircle(ink, 3.dp.toPx(), Offset(0f, size.height / 2))
                drawCircle(ink, 3.dp.toPx(), Offset(size.width, size.height / 2))
            }
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(50)).background(Hz.surface2), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, tint = ink, modifier = Modifier.size(16.dp))
            }
        }
        if (caption != null) Text(caption, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            color = Hz.muted, maxLines = 1, textAlign = TextAlign.Center)
    }
}
