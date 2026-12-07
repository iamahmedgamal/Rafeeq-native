@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package eg.rafeeq.app.family.ui

import androidx.compose.foundation.Canvas
import eg.rafeeq.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.Vitals
import eg.rafeeq.app.family.VitalsTimes
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The vitals section (VitalsLog.jsx, Family.jsx:684): six types, the newest reading on each card with its
 * verdict, the red-flag line when there is one, a form for a new reading, and the log for the chosen type.
 * Everything is computed by Vitals, which is pinned to the legacy rules by VitalsParityTest.
 */
@Composable
fun VitalsTab(ui: FamilyUi, ink: Color, onSave: (String, Map<String, String?>) -> Unit, onRemove: (String) -> Unit) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    var typeId by remember { mutableStateOf(Vitals.TYPES.first().id) }
    var form by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var ctx by remember { mutableStateOf("fasting") }
    var note by remember { mutableStateOf("") }
    var atMillis by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf("") }
    var confirmId by remember { mutableStateOf("") }
    val type = Vitals.typeOf(typeId) ?: Vitals.TYPES.first()
    val adult = FamilyLogic.isAdultMember(ui.active)
    val rows = ui.memberVitals(typeId)
    val verdict = Vitals.classify(rows.firstOrNull(), adult)
    val timeFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.forLanguageTag("ar-EG")) }

    fun tone(level: String): Color = when (level) {
        "ok" -> p.brand
        "watch" -> p.brass
        "high" -> p.warning
        "red" -> p.danger
        else -> p.nile
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // VitalsLog.jsx: a brand-to-emerald header with white text and the activity mark.
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                .background(Brush.linearGradient(listOf(p.brand, Color(0xFF047857)))).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.lucide_activity), null, Modifier.size(16.dp), tint = Color.White)
                Text("قراءات " + ui.active.name, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            Text(
                Vitals.DISCLAIMER + " القراءات محفوظة على موبايلك بس.",
                fontSize = 12.sp, lineHeight = 18.sp, color = Color(0xD9FFFFFF)
            )
        }

        // Only a type with a reading gets a card: a card that exists to hold nothing is not a card, it is a box
        // with a label in it. The single «مفيش قراءات» below stands for the whole screen when nothing is recorded,
        // and the form's own type row is what picks a type, so nothing is lost by not drawing the empty ones.
        val recordedTypes = Vitals.TYPES.filter { ui.latestVital(it.id) != null }
        if (recordedTypes.isEmpty()) {
            MutedText("مفيش قراءات")
        }
        recordedTypes.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { t ->
                    val last = ui.latestVital(t.id)
                    val v = Vitals.classify(last, adult)
                    val active = t.id == typeId
                    val shape = RoundedCornerShape(18.dp)
                    Column(
                        Modifier.weight(1f).clip(shape)
                            .background(
                                if (active) (if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash)
                                else (if (dark) p.night2 else Color.White)
                            )
                            .border(
                                if (active) 2.dp else 1.dp,
                                if (active) p.brand else (if (dark) p.nightLine else p.line),
                                shape
                            )
                            .clickable { typeId = t.id; form = emptyMap(); confirmId = "" }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(t.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFFCBD5E1) else Color(0xFF475569))
                            Icon(painterResource(iconFor(t.id)), null, Modifier.size(14.dp), tint = if (dark) Color(0xFF94A3B8) else Color(0xFF475569))
                        }
                        if (last != null) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(Vitals.format(last), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                                Text(" " + t.unit, fontSize = 12.sp, color = if (dark) Color(0xFF94A3B8) else Color(0xFF475569))
                            }
                            val series = Vitals.seriesOf(ui.memberVitals(t.id))
                            if (series.size >= 2) Spark(series, tone(v.level), Modifier.fillMaxWidth().height(28.dp))
                            if (v.label.isNotBlank()) {
                                val (chipBg, chipFg) = chipTone(v.level, dark)
                                Box(Modifier.clip(RoundedCornerShape(50)).background(chipBg).padding(horizontal = 8.dp, vertical = 2.dp)) {
                                    Text(v.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = chipFg)
                                }
                            }
                        }
                    }
                }
                // A lone card takes the whole row: a Spacer here would leave a hole the size of a card that
                // does not exist.
            }
        }

        if (verdict.level == "red") {
            // The one state that has to look different: legacy's bordered alert with its warning mark.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(if (dark) Color(0x33EF4444) else Color(0xFFFEE2E2))
                    .border(1.dp, if (dark) Color(0x66EF4444) else Color(0xFFFCA5A5), RoundedCornerShape(18.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    painterResource(R.drawable.lucide_alert_triangle), null, Modifier.size(16.dp),
                    tint = if (dark) Color(0xFFFCA5A5) else Color(0xFF991B1B)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(verdict.label + ".", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = if (dark) Color(0xFFFECDD3) else Color(0xFF991B1B))
                    Text(verdict.note, fontSize = 12.sp, lineHeight = 18.sp, color = if (dark) Color(0xFFFECDD3) else Color(0xFF7F1D1D))
                    Text(verdict.red, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFFFECDD3) else Color(0xFF991B1B))
                }
            }
        } else if (verdict.note.isNotBlank()) {
            RfCard(Modifier.fillMaxWidth()) {
                Text(verdict.label + ":", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink)
                MutedText(verdict.note)
            }
        }

        RfCard(Modifier.fillMaxWidth()) {
            Text("سجّل قراءة " + type.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ink)
            // The type row the cards used to be: with the empty cards gone this is how a first reading is entered.
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Vitals.TYPES.forEach { t -> RfChip(t.label, t.id == typeId) { typeId = t.id; form = emptyMap(); confirmId = "" } }
            }
            type.fields.forEach { field ->
                OutlinedTextField(
                    form[field.id] ?: "",
                    { form = form + (field.id to it) },
                    label = { Text(field.label, fontSize = 12.sp) },
                    placeholder = { Text(type.unit, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (type.pulse) {
                OutlinedTextField(
                    form["pulse"] ?: "",
                    { form = form + ("pulse" to it) },
                    label = { Text("النبض (اختياري)", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (type.contexts.isNotEmpty()) {
                MutedText("وقت القياس")
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    type.contexts.forEach { option -> RfChip(option.label, option.id == ctx) { ctx = option.id } }
                }
            }
            // A picker rather than a typed string: nothing is parsed, so nothing falls back to now unseen.
            VitalsWhenField(atMillis, { atMillis = it; error = "" }, enabled = ui.editable, error = error.isNotEmpty())
            OutlinedTextField(
                note,
                { note = Vitals.noteInput(it) },
                label = { Text("ملاحظة (اختياري)", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            // The limit is visible before it is reached, not only when typing stops working.
            Text(note.length.toString() + "/" + Vitals.NOTE_MAX, fontSize = 12.sp, color = if (dark) Color(0xFF94A3B8) else Color(0xFF475569))
            if (error.isNotEmpty()) Text(error, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.danger)
            RfButton("حفظ القراءة", {
                val nowMs = System.currentTimeMillis()
                val at = VitalsTimes.resolve(atMillis, nowMs)
                // Legacy caps the picker at now plus sixty seconds. A time past that is refused and said out
                // loud; clamping it to now would store a reading at a time the user never chose.
                if (!VitalsTimes.isAllowed(at, nowMs)) {
                    error = "الوقت في المستقبل — اختر وقتًا حتى الآن"
                    return@RfButton
                }
                val raw = HashMap<String, String?>(form)
                if (type.contexts.isNotEmpty()) raw["ctx"] = ctx
                raw["note"] = note
                raw["at"] = at.toString()
                onSave(typeId, raw)
                form = emptyMap()
                note = ""
                atMillis = null
                error = ""
            }, enabled = ui.editable)
        }

        Text("السجل (" + rows.size + ")", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ink)
        if (rows.isEmpty()) MutedText("لسه مفيش قراءات " + type.label + ".")
        rows.take(30).forEach { row ->
            val v = Vitals.classify(row, adult)
            RfCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(Vitals.format(row), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                    Text(" " + type.unit, fontSize = 12.sp, color = p.nile)
                    if (row.pulse != null) Text(" · نبض " + row.pulse.toLong(), fontSize = 12.sp, color = p.nile)
                    Spacer(Modifier.weight(1f))
                    if (v.label.isNotBlank()) Text(v.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tone(v.level))
                }
                val ctxLabel = type.contexts.firstOrNull { it.id == row.ctx }?.label
                MutedText(
                    Vitals.formatTime(row.at) +
                        (if (ctxLabel != null) " · " + ctxLabel else "") +
                        (if (row.note.isNotBlank()) " · " + row.note else "")
                )
                if (ui.editable) {
                    RfButton(if (confirmId == row.id) "تأكيد الحذف" else "حذف", {
                        if (confirmId == row.id) {
                            onRemove(row.id)
                            confirmId = ""
                        } else {
                            confirmId = row.id
                        }
                    })
                }
            }
        }
    }
}

/** The sparkline on a type card: the newest twenty readings, oldest to newest. */
@Composable
private fun Spark(values: List<Double>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val min = values.min()
        val max = values.max()
        val span = if (max - min == 0.0) 1.0 else max - min
        val step = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = step * index
            val y = size.height - 4f - ((value - min) / span).toFloat() * (size.height - 8f)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(color, radius = 2.6f, center = Offset(size.width, size.height - 4f - ((values.last() - min) / span).toFloat() * (size.height - 8f)))
    }
}

/** The verdict chips: legacy's five tones, each with its dark pair. */
private fun chipTone(level: String, dark: Boolean): Pair<Color, Color> = if (dark) when (level) {
    "ok" -> Color(0x2610B981) to Color(0xFF6EE7B7)
    "watch" -> Color(0x26F59E0B) to Color(0xFFFCD34D)
    "high" -> Color(0x26F97316) to Color(0xFFFDBA74)
    "red" -> Color(0x33EF4444) to Color(0xFFFCA5A5)
    else -> Color(0x1AFFFFFF) to Color(0xFFCBD5E1)
} else when (level) {
    "ok" -> Color(0xFFD1FAE5) to Color(0xFF065F46)
    "watch" -> Color(0xFFFEF3C7) to Color(0xFF78350F)
    "high" -> Color(0xFFFFEDD5) to Color(0xFF7C2D12)
    "red" -> Color(0xFFFEE2E2) to Color(0xFF991B1B)
    else -> Color(0xFFF1F5F9) to Color(0xFF334155)
}

/** The mark on each type card, the same six the legacy maps in ICONS. */
private fun iconFor(id: String): Int = when (id) {
    "bp" -> R.drawable.lucide_gauge
    "sugar" -> R.drawable.lucide_droplet
    "temp" -> R.drawable.lucide_thermometer
    "spo2" -> R.drawable.lucide_wind
    "pulse" -> R.drawable.lucide_heart_pulse
    else -> R.drawable.lucide_scale
}
