@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package eg.rafeeq.app.family.ui

import androidx.compose.foundation.Canvas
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
        RfCard(Modifier.fillMaxWidth()) {
            Text("قراءات " + ui.active.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ink)
            MutedText(Vitals.DISCLAIMER + " القراءات محفوظة على موبايلك بس.")
        }

        // The six type cards, two per row, each with the newest value and its sparkline.
        Vitals.TYPES.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { t ->
                    val last = ui.latestVital(t.id)
                    val v = Vitals.classify(last, adult)
                    RfCard(Modifier.weight(1f), onClick = { typeId = t.id; form = emptyMap(); confirmId = "" }) {
                        Text(t.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ink)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(if (last == null) "--" else Vitals.format(last), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = ink)
                            Text(" " + t.unit, fontSize = 10.sp, color = p.nile)
                        }
                        val series = Vitals.seriesOf(ui.memberVitals(t.id))
                        if (series.size >= 2) Spark(series, tone(v.level), Modifier.fillMaxWidth().height(28.dp))
                        if (v.label.isNotBlank()) Text(v.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tone(v.level))
                        else if (last == null) MutedText("مفيش قراءات", size = 10)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        if (verdict.level == "red") {
            RfCard(Modifier.fillMaxWidth()) {
                Text(verdict.label + ".", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.danger)
                MutedText(verdict.note)
                Text(verdict.red, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = p.danger)
            }
        } else if (verdict.note.isNotBlank()) {
            RfCard(Modifier.fillMaxWidth()) {
                Text(verdict.label + ":", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ink)
                MutedText(verdict.note)
            }
        }

        RfCard(Modifier.fillMaxWidth()) {
            Text("سجّل قراءة " + type.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ink)
            type.fields.forEach { field ->
                OutlinedTextField(
                    form[field.id] ?: "",
                    { form = form + (field.id to it) },
                    label = { Text(field.label, fontSize = 11.sp) },
                    placeholder = { Text(type.unit, fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (type.pulse) {
                OutlinedTextField(
                    form["pulse"] ?: "",
                    { form = form + ("pulse" to it) },
                    label = { Text("النبض (اختياري)", fontSize = 11.sp) },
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
                label = { Text("ملاحظة (اختياري)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            // The limit is visible before it is reached, not only when typing stops working.
            Text(note.length.toString() + "/" + Vitals.NOTE_MAX, fontSize = 10.sp, color = if (dark) Color(0xFF94A3B8) else Color(0xFF475569))
            if (error.isNotEmpty()) Text(error, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = p.danger)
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
                    Text(" " + type.unit, fontSize = 10.sp, color = p.nile)
                    if (row.pulse != null) Text(" · نبض " + row.pulse.toLong(), fontSize = 10.sp, color = p.nile)
                    Spacer(Modifier.weight(1f))
                    if (v.label.isNotBlank()) Text(v.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tone(v.level))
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
