package eg.rafeeq.app.worship.qibla

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.fullScreenInsets
import kotlin.math.cos
import kotlin.math.sin
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** Heading seam: null = no sensor / no reading yet. Tests inject fakes. */
interface HeadingSource {
    @Composable fun headingDeg(): State<Float?>

    /** True while the sensor itself reports low/unreliable accuracy (calibration needed). */
    @Composable fun accuracyLow(): State<Boolean> = remember { mutableStateOf(false) }
}

object SensorHeadingSource : HeadingSource {
    @Composable
    override fun headingDeg(): State<Float?> {
        val context = LocalContext.current
        val state = remember { mutableStateOf<Float?>(null) }
        DisposableEffect(context) {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            if (sm == null || sensor == null) {
                state.value = null
                onDispose { }
            } else {
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        val r = FloatArray(9)
                        SensorManager.getRotationMatrixFromVector(r, event.values)
                        val o = FloatArray(3)
                        SensorManager.getOrientation(r, o)
                        val raw = (Math.toDegrees(o[0].toDouble()) + 360.0) % 360.0
                        // Low-pass along the shortest arc: the dial settles instead of
                        // shaking with every raw reading, and never spins across 359→0.
                        state.value = Qibla.smoothHeadingDeg(state.value?.toDouble(), raw).toFloat()
                    }
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                }
                sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                onDispose { sm.unregisterListener(listener) }
            }
        }
        return state
    }

    @Composable
    override fun accuracyLow(): State<Boolean> {
        val context = LocalContext.current
        val state = remember { mutableStateOf(false) }
        DisposableEffect(context) {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            if (sm == null || sensor == null) {
                onDispose { }
            } else {
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {}
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                        state.value = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
                            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
                    }
                }
                sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                onDispose { sm.unregisterListener(listener) }
            }
        }
        return state
    }
}

/**
 * Standalone qibla screen. Root uses fullScreenInsets (edge-to-edge
 * correct on targetSdk 36 from day one); never mount inside
 * ScreenScaffold or the inset double-counts.
 *
 * The caller resolves the place (explicit GPS, chosen city, or Cairo by
 * default); no sensor = static bearing shown, needle does not pretend to move.
 *
 * The dial (Ahmed, 2026-12-15: «شكل البوصلة وحش جدًا… شوفوا حاجة أونلاين
 * تاخدوها حلوة» — reference only, drawn from scratch in Rafeeq's identity):
 * a deep Nile-night face with a thin brass rim, degree ticks every 5° with
 * numerals every 30°, Arabic cardinal words, a tapered brass needle with a
 * mint counter-tail and the Kaaba at its tip, and a fixed marker at the top
 * for the phone's own forward direction. The old dial was a flat mint disc
 * with a brass ring and a brass needle — ring and needle the same colour, no
 * letters, no numerals.
 */
@Composable
fun QiblaScreen(
    lat: Double?,
    lng: Double?,
    locationLabelAr: String?,
    headingSource: HeadingSource = SensorHeadingSource,
    onBack: (() -> Unit)? = null,
    usingGps: Boolean = false,
    onAskLocation: (() -> Unit)? = null,
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val heading by headingSource.headingDeg()
    val accuracyLow by headingSource.accuracyLow()
    val haptics = LocalHapticFeedback.current
    Column(
        // Extra bottom room: the floating R button overlays the bottom corner,
        // and the last guidance line used to run underneath it.
        Modifier.fillMaxSize().fullScreenInsets()
            .padding(start = RafeeqSpacing.md, end = RafeeqSpacing.md, top = RafeeqSpacing.md, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control))
                .background(p.nile)
                .padding(RafeeqSpacing.md),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                // زر الرجوع سهم في أول الصف بهدف لمس 48dp، زي باقي الشاشات (b7-3).
                if (onBack != null) {
                    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(RafeeqRadius.control))
                            .clickable(role = Role.Button, onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(if (isRtl) R.drawable.rf_arrow_right else R.drawable.rf_arrow_left),
                            contentDescription = WorshipChrome.tr("رجوع"),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    Text(
                        WorshipChrome.tr("اتجاه القبلة"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = RafeeqType.title,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        locationLabelAr ?: WorshipChrome.tr("القاهرة"),
                        color = p.mint,
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Contextual re-ask: whoever skipped location at first run meets the
        // request here, where the compass actually needs it — not before.
        if (!usingGps && onAskLocation != null) {
            RfButtonSecondary(WorshipChrome.tr("حسب موقعي"), onAskLocation, Modifier.fillMaxWidth())
        }

        if (lat == null || lng == null) {
            Text(
                WorshipChrome.tr("فعّل الموقع أو اختار مدينتك من إعدادات الصلاة."),
                fontSize = RafeeqType.body,
                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
            )
            return@Column
        }

        val bearing = Qibla.bearingDeg(lat, lng)
        // Magnetic north is not true north: at Cairo's longitude the two are four to five degrees apart, and the
        // compass sensor reports the magnetic one. GeomagneticField is the device's own model, so the correction
        // needs no network and no dependency, and it follows the coordinates and the date.
        val declination = remember(lat, lng) {
            runCatching {
                android.hardware.GeomagneticField(lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis()).declination
            }.getOrDefault(0f)
        }
        val h = heading?.let { Qibla.trueHeading(it.toDouble(), declination.toDouble()) }
        val needle = Qibla.displayNeedleDeg(bearing, h)
        val aligned = h != null && Qibla.isAligned(bearing, h)

        // One gentle tap the moment the phone faces the qibla; not a buzz loop.
        LaunchedEffect(aligned) {
            if (aligned) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }

        // The bearing is the hero, above the dial, not a caption under it.
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${bearing.toInt()}°",
                fontWeight = FontWeight.Bold,
                fontSize = RafeeqType.display,
                lineHeight = RafeeqType.lineHeight(RafeeqType.display),
                textAlign = TextAlign.Center,
            )
            Text(
                WorshipChrome.tr("القبلة {dir} من الشمال", mapOf("dir" to (Qibla.directionAr(bearing)))),
                fontSize = RafeeqType.body,
                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                textAlign = TextAlign.Center,
            )
        }

        // weight(1f): the compass takes the room the screen actually has and centres
        // in it, instead of a fixed block leaving dead space under the texts.
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val dialSize = minOf(maxWidth, maxHeight, 320.dp)
            // A compass is not text: under RTL the canvas mirrors horizontally
            // and the needle pointed to the wrong side of north. Pin LTR.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Canvas(Modifier.size(dialSize)) {
                val center = Offset(size.width / 2, size.height / 2)
                val radius = size.minDimension / 2 - 6.dp.toPx()
                val headingDeg = h ?: 0.0

                // Soft ground shadow, then the face: deep Nile-night in dark,
                // a light mint-wash face in light (the dark face with pale
                // turquoise numerals read washed-out on a light page), so
                // ticks and numerals keep readable contrast in both.
                drawCircle(color = p.nile.copy(alpha = .18f), radius = radius, center = center + Offset(0f, 6.dp.toPx()))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = if (dark) listOf(p.nile, p.night2, p.night) else listOf(Color.White, p.mintWash, p.mint),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
                // Thin brass rim, and a mint hairline just inside it. When the
                // phone faces the qibla the rim turns brand-bright and thickens.
                drawCircle(
                    color = if (aligned) p.brandLight else p.brass,
                    radius = radius - 1.dp.toPx(),
                    center = center,
                    style = Stroke(width = if (aligned) 3.5.dp.toPx() else 2.dp.toPx()),
                )
                drawCircle(
                    color = if (dark) p.mint.copy(alpha = .35f) else p.brand.copy(alpha = .45f),
                    radius = radius - 7.dp.toPx(),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
                // Inner guide ring the needle tip travels on.
                drawCircle(
                    color = if (dark) p.mint.copy(alpha = .16f) else p.brand.copy(alpha = .28f),
                    radius = radius * .66f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )

                fun pointAt(deg: Double, r: Float): Offset {
                    val a = Math.toRadians(deg - headingDeg - 90.0)
                    return Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat())
                }

                // Degree ticks every 5°: short and quiet, longer every 30°,
                // longest and brass at the cardinal points.
                for (deg in 0 until 360 step 5) {
                    val cardinal = deg % 90 == 0
                    val major = deg % 30 == 0
                    val len = when {
                        cardinal -> 15.dp.toPx()
                        major -> 11.dp.toPx()
                        else -> 6.dp.toPx()
                    }
                    drawLine(
                        color = when {
                            cardinal -> if (dark) p.brass else p.goldDeep
                            major -> if (dark) p.mint.copy(alpha = .85f) else p.nile.copy(alpha = .85f)
                            else -> if (dark) p.mint.copy(alpha = .38f) else p.brand.copy(alpha = .55f)
                        },
                        start = pointAt(deg.toDouble(), radius - 10.dp.toPx() - len),
                        end = pointAt(deg.toDouble(), radius - 10.dp.toPx()),
                        strokeWidth = if (cardinal) 2.5.dp.toPx() else 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // Numerals every 30° and the Arabic cardinal words, drawn
                // upright at their dial positions (the positions rotate with
                // the dial; the glyphs never tilt).
                val numeralPaint = Paint().apply {
                    isAntiAlias = true
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textSize = 11.dp.toPx()
                    color = (if (dark) p.mint.copy(alpha = .75f) else p.nile).toArgb()
                }
                val cardinalPaint = Paint().apply {
                    isAntiAlias = true
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textSize = 15.dp.toPx()
                }
                with(drawContext.canvas.nativeCanvas) {
                    for (deg in 0 until 360 step 30) {
                        if (deg % 90 == 0) continue
                        val pos = pointAt(deg.toDouble(), radius - 36.dp.toPx())
                        drawText(deg.toString(), pos.x, pos.y + 4.dp.toPx(), numeralPaint)
                    }
                    val cardinals = listOf(0 to WorshipChrome.tr("شمال"), 90 to WorshipChrome.tr("شرق"), 180 to WorshipChrome.tr("جنوب"), 270 to WorshipChrome.tr("غرب"))
                    for ((deg, word) in cardinals) {
                        cardinalPaint.color = (if (deg == 0) (if (dark) p.brass else p.goldDeep) else if (dark) Color.White else p.ink).toArgb()
                        val pos = pointAt(deg.toDouble(), radius - 40.dp.toPx())
                        drawText(word, pos.x, pos.y + 5.dp.toPx(), cardinalPaint)
                    }
                }

                // Fixed forward marker at the top: where the phone itself
                // points. The needle is aligned when it meets this marker.
                val marker = Path().apply {
                    moveTo(center.x, center.y - radius + 12.dp.toPx())
                    lineTo(center.x - 7.dp.toPx(), center.y - radius - 2.dp.toPx())
                    lineTo(center.x + 7.dp.toPx(), center.y - radius - 2.dp.toPx())
                    close()
                }
                drawPath(marker, color = if (aligned) p.brand else if (dark) p.mint else p.nile)

                // Tapered needle: brass toward the Kaaba, a short mint
                // counter-tail behind, so direction reads at a glance and the
                // needle never matches the rim's colour weight.
                val needleAngle = Math.toRadians(Qibla.canvasAngleDeg(needle))
                val dir = Offset(cos(needleAngle).toFloat(), sin(needleAngle).toFloat())
                val side = Offset(-dir.y, dir.x)
                val tipR = radius * 0.56f
                val tip = center + dir * tipR
                val baseHalf = 7.dp.toPx()
                val needlePath = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(center.x + side.x * baseHalf, center.y + side.y * baseHalf)
                    lineTo(center.x - side.x * baseHalf, center.y - side.y * baseHalf)
                    close()
                }
                drawPath(needlePath, color = if (aligned) p.brand else if (dark) p.brass else p.goldDeep)
                val tailPath = Path().apply {
                    val tail = center - dir * (radius * .34f)
                    moveTo(tail.x, tail.y)
                    lineTo(center.x + side.x * baseHalf * .8f, center.y + side.y * baseHalf * .8f)
                    lineTo(center.x - side.x * baseHalf * .8f, center.y - side.y * baseHalf * .8f)
                    close()
                }
                drawPath(tailPath, color = if (dark) p.mint.copy(alpha = .8f) else p.brand.copy(alpha = .75f))

                // Kaaba marker at the needle tip: a dark cube with a brass
                // band and door, ringed in white so it reads on the deep face.
                val half = 11.dp.toPx()
                drawRoundRect(
                    color = Color(0xFF101418),
                    topLeft = Offset(tip.x - half, tip.y - half),
                    size = Size(half * 2, half * 2),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )
                drawRect(
                    color = p.brass,
                    topLeft = Offset(tip.x - half, tip.y - half + 3.5.dp.toPx()),
                    size = Size(half * 2, 4.dp.toPx()),
                )
                drawRect(
                    color = p.brass,
                    topLeft = Offset(tip.x + 2.dp.toPx(), tip.y + 1.dp.toPx()),
                    size = Size(5.dp.toPx(), half - 1.dp.toPx()),
                )
                drawRoundRect(
                    color = if (dark) Color.White.copy(alpha = .9f) else p.nile.copy(alpha = .9f),
                    topLeft = Offset(tip.x - half, tip.y - half),
                    size = Size(half * 2, half * 2),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx()),
                )

                // Layered centre cap: brass ring, Nile heart, mint point.
                drawCircle(color = p.brass, radius = 9.dp.toPx(), center = center)
                drawCircle(color = p.nile, radius = 6.5.dp.toPx(), center = center)
                drawCircle(color = if (dark) p.mint else p.paper, radius = 2.5.dp.toPx(), center = center)
            }
            }
        }

        Text(
            when {
                h == null -> WorshipChrome.tr("مفيش حساس بوصلة، فالاتجاه ثابت.")
                aligned -> WorshipChrome.tr("انت مواجه القبلة دلوقتي.")
                needle > 0 -> WorshipChrome.tr("لف يمين لحد ما الإبرة تستقر فوق.")
                else -> WorshipChrome.tr("لف شمال لحد ما الإبرة تستقر فوق.")
            },
            fontWeight = if (aligned) FontWeight.Bold else FontWeight.Normal,
            fontSize = RafeeqType.body,
            lineHeight = RafeeqType.lineHeight(RafeeqType.body),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
        Text(
            if (accuracyLow)
                WorshipChrome.tr("الحساس محتاج معايرة: حرّك الموبايل على شكل 8 بعيد عن المعادن والمغناطيس.")
            else
                WorshipChrome.tr("بعيد عن المعادن والمغناطيس، وحرّك الموبايل على شكل 8 لو الاتجاه بيهتز."),
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
    }
}
