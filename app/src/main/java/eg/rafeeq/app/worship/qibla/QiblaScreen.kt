package eg.rafeeq.app.worship.qibla

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.fullScreenInsets
import kotlin.math.cos
import kotlin.math.sin

/** Heading seam: null = no sensor / no reading yet. Tests inject fakes. */
interface HeadingSource {
    @Composable fun headingDeg(): State<Float?>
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
                        state.value = ((Math.toDegrees(o[0].toDouble()) + 360.0) % 360.0).toFloat()
                    }
                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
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
 */
@Composable
fun QiblaScreen(
    lat: Double?,
    lng: Double?,
    locationLabelAr: String?,
    headingSource: HeadingSource = SensorHeadingSource,
    onBack: (() -> Unit)? = null,
) {
    val p = LocalRafeeq.current
    val heading by headingSource.headingDeg()
    Column(
        Modifier.fillMaxSize().fullScreenInsets().padding(RafeeqSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
    ) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(p.nile)
                .padding(RafeeqSpacing.md),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    Text(
                        "اتجاه القبلة",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = RafeeqType.title,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        locationLabelAr ?: "القاهرة",
                        color = p.mint,
                        fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                    )
                }
                // Back lives inside the screen header; a lane wrapper button above the
                // full-screen root squeezed the compass and double-counted insets.
                if (onBack != null) Text(
                    "رجوع",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = RafeeqType.body,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onBack)
                        .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm),
                )
            }
        }

        if (lat == null || lng == null) {
            Text(
                "فعّل الموقع أو اختار مدينتك من إعدادات الصلاة.",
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
        val needle = if (h != null) Qibla.needleDeg(bearing, h) else 0.0
        val aligned = h != null && Qibla.isAligned(bearing, h)

        // weight(1f): the compass takes the room the screen actually has and centres
        // in it, instead of a fixed block leaving dead space under the texts.
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(260.dp)) {
                val center = Offset(size.width / 2, size.height / 2)
                val radius = size.minDimension / 2 - 8.dp.toPx()
                drawCircle(color = p.mint, radius = radius, center = center)
                drawCircle(color = p.brass, radius = radius, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
                drawCircle(color = p.brand.copy(alpha = .35f), radius = radius * .72f, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()))
                // Degree ticks every 30 degrees; longer at the cardinal points.
                for (deg in 0 until 360 step 30) {
                    val a = Math.toRadians(deg - (h ?: 0.0) - 90.0)
                    val inner = radius - if (deg % 90 == 0) 16.dp.toPx() else 10.dp.toPx()
                    drawLine(color = p.nile.copy(alpha = .55f),
                        start = Offset(center.x + inner * cos(a).toFloat(), center.y + inner * sin(a).toFloat()),
                        end = Offset(center.x + radius * cos(a).toFloat(), center.y + radius * sin(a).toFloat()),
                        strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
                // North tick, rotates opposite heading so it stays true.
                val northAngle = Math.toRadians((-(h ?: 0.0)) - 90.0)
                drawLine(
                    color = p.nile,
                    start = Offset(
                        center.x + (radius - 18.dp.toPx()) * cos(northAngle).toFloat(),
                        center.y + (radius - 18.dp.toPx()) * sin(northAngle).toFloat(),
                    ),
                    end = Offset(
                        center.x + radius * cos(northAngle).toFloat(),
                        center.y + radius * sin(northAngle).toFloat(),
                    ),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                // Qibla needle, brass; brand teal when aligned.
                val needleAngle = Math.toRadians(needle - 90.0)
                drawLine(
                    color = if (aligned) p.brand else p.brass,
                    start = center,
                    end = Offset(
                        center.x + (radius - 24.dp.toPx()) * cos(needleAngle).toFloat(),
                        center.y + (radius - 24.dp.toPx()) * sin(needleAngle).toFloat(),
                    ),
                    strokeWidth = 6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                // Kaaba marker: a small dark square with a brass band at the needle tip.
                val tip = Offset(center.x + (radius - 24.dp.toPx()) * cos(needleAngle).toFloat(), center.y + (radius - 24.dp.toPx()) * sin(needleAngle).toFloat())
                drawRect(color = p.nile, topLeft = Offset(tip.x - 11.dp.toPx(), tip.y - 11.dp.toPx()), size = androidx.compose.ui.geometry.Size(22.dp.toPx(), 22.dp.toPx()))
                drawRect(color = p.brass, topLeft = Offset(tip.x - 11.dp.toPx(), tip.y - 4.dp.toPx()), size = androidx.compose.ui.geometry.Size(22.dp.toPx(), 5.dp.toPx()))
                drawCircle(color = p.nile, radius = 6.dp.toPx(), center = center)
            }
        }

        Text(
            "القبلة ${bearing.toInt()}° ${Qibla.directionAr(bearing)}",
            fontWeight = FontWeight.ExtraBold,
            fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
        )
        Text(
            when {
                h == null -> "مفيش حساس بوصلة، فالاتجاه ثابت."
                aligned -> "انت مواجه القبلة دلوقتي."
                needle > 0 -> "لف يمين لحد ما الإبرة تستقر فوق."
                else -> "لف شمال لحد ما الإبرة تستقر فوق."
            },
            fontSize = RafeeqType.body,
            lineHeight = RafeeqType.lineHeight(RafeeqType.body),
        )
        Text(
            "بعيد عن المعادن والمغناطيس، وحرّك الموبايل على شكل 8 لو الاتجاه بيهتز.",
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )
    }
}
