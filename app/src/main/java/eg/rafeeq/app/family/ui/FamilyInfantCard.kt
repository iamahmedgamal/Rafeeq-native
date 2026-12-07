package eg.rafeeq.app.family.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.family.InfantLog
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.theme.LocalRafeeq
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * The quick daily infant log (InfantTracker.jsx), shown for a child who can be edited. A feed timer that keeps
 * running for whichever child started it, one-tap feed, diaper and sleep, and a temperature field. The counts
 * are the last 24 hours for the child on screen.
 */
@Composable
fun InfantTrackerCard(ui: FamilyUi, ink: Color, onAdd: (String, String) -> Unit, onRemove: (String) -> Unit) {
    val p = LocalRafeeq.current
    val child = ui.active
    var feedStart by remember { mutableStateOf<Triple<Long, String, String>?>(null) }
    var feedNote by remember { mutableStateOf("") }
    var elapsed by remember { mutableStateOf(0L) }
    var temp by remember { mutableStateOf("") }
    val clock = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("ar-EG")) }

    LaunchedEffect(feedStart) {
        val start = feedStart ?: return@LaunchedEffect
        while (true) {
            elapsed = (System.currentTimeMillis() - start.first) / 1000
            delay(1000)
        }
    }

    val counts = ui.infantCounts(System.currentTimeMillis())
    val rows = ui.activeInfantLogs

    RfCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("المتابعة اليومية السريعة (" + child.name + ")", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.weight(1f))
            MutedText("آخر 24 ساعة")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(1f)) {
                Text(counts.feeds.toString(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.brand)
                MutedText("رضعة", size = 10)
            }
            Column(Modifier.weight(1f)) {
                Text(counts.diapers.toString(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.nile)
                MutedText("حفاضة", size = 10)
            }
            Column(Modifier.weight(1f)) {
                Text(counts.sleeps.toString(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = p.brass)
                MutedText("قيلولة/نوم", size = 10)
            }
        }

        val running = feedStart
        if (running != null && running.second != child.id) {
            MutedText("مؤقت الرضاعة شغال لـ " + running.third + "، مش " + child.name + ". الإيقاف هيحفظه في سجل " + running.third + " بس. ارجع لملفه عشان تشوف التسجيل.")
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (running == null) {
                RfButton("بدء مؤقت رضاعة", { feedStart = Triple(System.currentTimeMillis(), child.id, child.name) }, enabled = ui.editable)
            } else {
                RfButton(
                    "إيقاف وحفظ لـ " + running.third + " (" + InfantLog.timerText(elapsed) + ")",
                    {
                        onAdd("feed", InfantLog.feedDetail(running.first, System.currentTimeMillis(), feedNote))
                        feedStart = null
                        feedNote = ""
                    },
                    enabled = ui.editable
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RfButton("تسجيل رضعة فوراً", { onAdd("feed", "رضاعة سريعة / ببرونة") }, enabled = ui.editable)
            RfButton("حفاضة", { onAdd("diaper", "تغيير حفاضة") }, enabled = ui.editable)
            RfButton("نوم", { onAdd("sleep", "وقت نوم") }, enabled = ui.editable)
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                temp,
                { temp = it },
                label = { Text("تسجيل درجة الحرارة (مثال: 37.2)", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            RfButton("حفظ", {
                if (temp.isNotBlank()) {
                    onAdd("temp", InfantLog.tempDetail(temp))
                    temp = ""
                }
            }, enabled = ui.editable)
        }

        if (rows.isNotEmpty()) {
            rows.take(5).forEach { entry ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(InfantLog.labelFor(entry.type) + ": " + entry.detail, fontSize = 12.sp, color = ink, modifier = Modifier.weight(1f))
                    MutedText(Instant.ofEpochMilli(entry.ts).atZone(ZoneId.systemDefault()).format(clock), size = 10)
                    RfButton("حذف", { onRemove(entry.id) }, enabled = ui.editable)
                }
            }
        }
    }
}
