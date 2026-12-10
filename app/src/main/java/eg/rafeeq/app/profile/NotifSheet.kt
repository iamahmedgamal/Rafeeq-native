package eg.rafeeq.app.profile


import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.selectedOnFill
import eg.rafeeq.app.ui.theme.selectedText
import org.json.JSONObject

/* Notification sheet (App.jsx 643-730). Device work (audio preview, settings intent, test notification) is behind NotifActions. */

val ADHAN_STYLE_OPTIONS = listOf("voice" to "تنبيه صوتي باسم الصلاة", "silent" to "تنبيه صامت")
val APP_TONE_OPTIONS = listOf("default" to "النغمة الافتراضية للموبايل")
val PRAYER_ROWS = listOf("Fajr" to "الفجر", "Dhuhr" to "الظهر", "Asr" to "العصر", "Maghrib" to "المغرب", "Isha" to "العشاء")
val PRAYER_MODE_OPTIONS = listOf("adhan" to "صوت", "silent" to "صامت", "off" to "إيقاف")
/** HEALTH_FEATURES is false on this build, so the family advice row is not offered. */
val SMART_CAT_ROWS = listOf(
    Triple("smartAdhkar", "أذكار الصباح والمساء والنوم والجمعة", "تذكير يومي بأذكار الصباح والمساء والنوم وسورة الكهف"),
    Triple("smartFasting", "صيام الاثنين والخميس والأيام البيض", "تذكير ليلة الصيام بفضل صيام التطوع"),
    Triple("smartServices", "تذكيرات المصالح والفواتير والخدمات", "قراءة العداد وتجديد الأوراق الرسمية"),
    Triple("smartGeneral", "إشعارات عامة وتربوية ودينية", "رسائل تحفيزية وأدعية مختارة من رفيق"),
)
val SMART_MODE_OPTIONS = listOf(
    Triple("sound", "بصوت", R.drawable.lucide_volume_2),
    Triple("silent", "صامت", R.drawable.lucide_bell_off),
    Triple("off", "إيقاف", R.drawable.lucide_ban),
)

object NotifCopy {
    const val SILENT = "الوضع صامت حالياً."
    const val AUDIO_FAIL = "تعذر تشغيل الصوت، تأكد من رفع صوت الجهاز."
    const val TONE_OK = "تم تشغيل نغمة الإشعار"
    const val TONE_FAIL = "تأكد من رفع صوت الموبايل."
    const val PREPARING = "جاري تجهيز إشعار تجريبي..."
    const val TEST_FAIL = "فشل الاختبار: "
    const val FALLBACK = "حاول مرة أخرى."
    const val NO_SCHEDULE = "تعذر جدولة الإشعار."
}

interface NotifActions {
    fun previewAdhan() {}
    fun stopAdhan() {}
    /** Starts a 10-second preview of one recorded adhan sound (by catalogue id). */
    fun previewAdhanSound(id: String) {}
    fun stopAdhanSound() {}
    fun previewTone(id: String) {}
    fun openNotifSettings() {}
    fun testNotification() {}
    fun haptic() {}
}

object NoNotifActions : NotifActions

@Composable private fun label(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pfMuted())

/** 178 seconds reads "2:58" — the catalogue duration beside a recording's name. */
private fun formatAdhanSeconds(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/**
 * One row of the recorded-adhan picker: the name and duration, a preview
 * control (10 seconds, with a stop — the React AdhanPicker rule), and a
 * check on the chosen row. [onPick] null means the row is not a choice
 * (the after-adhan dua, which plays after the adhan, never as one).
 */
@Composable private fun AdhanPickRow(label: String, note: String, selected: Boolean, previewing: Boolean, onPreview: (() -> Unit)?, onPick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onPick != null) Modifier.clickable { onPick() } else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (selected) Text("✓", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = if (LocalIsDark.current) LocalRafeeq.current.mint else LocalRafeeq.current.selectedText)
            Column {
                Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = pfInk())
                Text(note, fontSize = 11.sp, color = pfMuted())
            }
        }
        if (onPreview != null) Text(
            if (previewing) "إيقاف" else "اسمع", fontSize = 12.sp, fontWeight = FontWeight.Bold,
            color = if (LocalIsDark.current) LocalRafeeq.current.mint else LocalRafeeq.current.selectedText,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onPreview() }.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/** Small three-way pill used inside the prayer and advice rows. */
@Composable private fun miniSeg(value: String, onChange: (String) -> Unit, options: List<Triple<String, String, Int?>>) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    // A state is a tint, an action is a fill: the chosen segment takes the selected family on a quiet track, so a
    // row of these reads as five settings rather than five buttons.
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(if (dark) p.night else p.line.copy(alpha = 0.45f)).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (k, l, ic) ->
            val sel = value == k
            Row(Modifier.clip(RoundedCornerShape(8.dp)).background(if (sel) (if (dark) p.night2 else p.selectedOnFill) else Color.Transparent).clickable { onChange(k) }.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (ic != null) { Icon(painterResource(ic), null, Modifier.size(12.dp), tint = if (sel) (if (dark) p.mint else p.selectedText) else (if (dark) Color(0xFF94A3B8) else Color(0xFF475569))); Spacer(Modifier.width(4.dp)) }
                Text(l, fontSize = 12.sp, fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.Bold, color = if (sel) (if (dark) p.mint else p.selectedText) else (if (dark) Color(0xFF94A3B8) else Color(0xFF475569)), maxLines = 1)
            }
        }
    }
}

@Composable private fun card(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.Transparent, border = BorderStroke(1.dp, pfLine())) { Column(content = content) }
}

@Composable private fun TimeField(value: String, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    Surface(shape = RoundedCornerShape(8.dp), color = if (dark) LocalRafeeq.current.night else Color.White, border = BorderStroke(1.dp, pfLine())) {
        Text(value, Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold,
            color = pfInk(), style = TextStyle(textDirection = TextDirection.Ltr), textAlign = TextAlign.Center)
    }
}

@Composable private fun TimeDialog(title: String, initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var hh by remember { mutableStateOf(initial.substringBefore(":").padStart(2, '0')) }
    var mm by remember { mutableStateOf(initial.substringAfter(":", "00").padStart(2, '0')) }
    val ok = Regex("^([01]\\d|2[0-3])$").matches(hh) && Regex("^[0-5]\\d$").matches(mm)
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = pfCard()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = pfInk())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(hh, { hh = it.filter(Char::isDigit).take(2) }, Modifier.width(72.dp), singleLine = true, textStyle = TextStyle(textDirection = TextDirection.Ltr))
                    Text(":", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = pfInk())
                    OutlinedTextField(mm, { mm = it.filter(Char::isDigit).take(2) }, Modifier.width(72.dp), singleLine = true, textStyle = TextStyle(textDirection = TextDirection.Ltr))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ onDismiss() }, Modifier.weight(1f)) { Text("إلغاء", color = pfMuted(), fontWeight = FontWeight.Bold) }
                    Button({ onDone("$hh:$mm") }, Modifier.weight(1f), enabled = ok, colors = ButtonDefaults.buttonColors(containerColor = LocalRafeeq.current.brand)) { Text("حفظ", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/**
 * Body of the "تنبيهات الصلاة" sheet. [remote] is the cached remote audio config; only `disabledTones` is read here.
 * [message] is the sheet's status line (preview result or test-notification result).
 */
@Composable
fun NotifSheetBody(
    prefs: NotifPrefs, policy: AdvicePolicy, remote: JSONObject?, message: String, previewPlaying: Boolean, testBusy: Boolean,
    onChange: (NotifPrefs) -> Unit, actions: NotifActions = NoNotifActions, isNative: Boolean = true,
    alarmNote: String = "", onFixAlarms: (() -> Unit)? = null,
    /** The recorded-adhan choice (own key `rfq_adhan_sound_v1`), its saver, the id currently previewing, and the raw-resource lookup that hides rows whose recording is not bundled. */
    adhanChoice: AdhanSounds.AdhanChoice = AdhanSounds.AdhanChoice(), onAdhanChange: (AdhanSounds.AdhanChoice) -> Unit = {},
    adhanPreviewId: String? = null, rawExists: (String) -> Boolean = { false },
) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    var timeEdit by remember { mutableStateOf<String?>(null) }
    var openSmart by remember { mutableStateOf<String?>(null) }
    var undoPrefs by remember { mutableStateOf<NotifPrefs?>(null) }
    var undoMessage by remember { mutableStateOf("") }
    // The undo line is a few seconds, not a dialog: quiet control, loud confirmation, then it goes.
    LaunchedEffect(undoPrefs) { if (undoPrefs != null) { kotlinx.coroutines.delay(6000); undoPrefs = null } }
    val mutedText = pfMuted()
    val disabledTones = remember(remote) { remote?.optJSONArray("disabledTones")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList() }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Said here because this is where the switches are: an alarm that arrives late, or one that was never set,
        // looks identical to a working one from the outside.
        if (alarmNote.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (dark) p.night else p.paper)
                    .then(if (onFixAlarms != null) Modifier.clickable { actions.haptic(); onFixAlarms() } else Modifier)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.lucide_alarm_clock), null, Modifier.size(14.dp), tint = mutedText)
                Text(alarmNote, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pfInk())
            }
        }
        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                label("كل صلاة")
                // A quiet tonal chip, not a red one: muting is reversible, and red is destructive and failure now.
                // It also states the condition instead of firing one way, so it never argues with the five rows
                // underneath it that already spell out each prayer's state.
                val audible = prefs.anyPrayerAudible()
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(if (dark) p.night else p.paper)
                        .clickable {
                            actions.haptic()
                            undoPrefs = prefs
                            undoMessage = if (audible) "اتكتمت كل الصلوات." else "اتشغّلت كل الصلوات."
                            onChange(if (audible) prefs.withAllPrayersOff() else prefs.withAllPrayersOn())
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        painterResource(if (audible) R.drawable.lucide_bell_off else R.drawable.lucide_volume_2),
                        null, Modifier.size(13.dp), tint = mutedText
                    )
                    Text(
                        if (audible) "كتم الكل" else "تشغيل الكل",
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pfInk(), maxLines = 1
                    )
                }
            }
            card {
                PRAYER_ROWS.forEachIndexed { i, (k, lbl) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(lbl, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = pfInk())
                        miniSeg(prefs.prayers[k] ?: "adhan", { m -> actions.haptic(); onChange(prefs.withPrayer(k, m)) }, PRAYER_MODE_OPTIONS.map { Triple(it.first, it.second, null) })
                    }
                    if (i != PRAYER_ROWS.lastIndex) HorizontalDivider(color = pfLine())
                }
            }
            // One line of confirmation with an undo: the control is quiet, the confirmation is not.
            undoPrefs?.let { before ->
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(undoMessage, fontSize = 12.sp, color = mutedText)
                    Text(
                        "تراجع", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.selectedText,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        modifier = Modifier.clickable { actions.haptic(); onChange(before); undoPrefs = null }
                    )
                }
            }
        }

        Column {
            label("نمط التنبيه", Modifier.padding(bottom = 8.dp))
            // The preview belongs inside the control it previews. A pill beside the track is the same defect as a
            // pill on the heading, one size smaller, so «اسمع» is the track's trailing segment: after a hairline,
            // in plain ink, never in the selected fill, because it is a thing to press and not a state.
            PfSegment(prefs.adhanStyle, { v -> actions.haptic(); onChange(prefs.copy(adhanStyle = v)) }, ADHAN_STYLE_OPTIONS.map { Triple(it.first, it.second, null) }) {
                Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { if (previewPlaying) actions.stopAdhan() else actions.previewAdhan() }.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.lucide_volume_2), null, Modifier.size(14.dp), tint = pfInk())
                    Spacer(Modifier.width(6.dp))
                    Text(if (previewPlaying) "إيقاف" else "اسمع", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pfInk(), maxLines = 1)
                }
            }
            // Recorded adhan (AdhanPicker.jsx, dec10 37ab3776): one recording for
            // every prayer, or a different one per prayer. The first row is the
            // app's own voice announcement — the default, because an adhan is
            // opt-in and no update switches a recording on by itself. A row is
            // offered ONLY when its recording is actually bundled in this build
            // (the React HEAD-probe rule, via a raw-resource lookup here).
            if (prefs.adhanStyle != "silent") {
                val available = AdhanSounds.availableSounds(rawExists)
                val afterDua = AdhanSounds.availableAfterDua(rawExists)
                Column(Modifier.padding(top = 12.dp)) {
                    label("تسجيل الأذان", Modifier.padding(bottom = 8.dp))
                    card {
                        AdhanPickRow(
                            label = "التنبيه الصوتي باسم الصلاة", note = "الافتراضي",
                            selected = adhanChoice.sound == AdhanSounds.ADHAN_NONE,
                            previewing = false, onPreview = null,
                            onPick = { actions.haptic(); onAdhanChange(adhanChoice.copy(sound = AdhanSounds.ADHAN_NONE)) }
                        )
                        if (available.isEmpty()) {
                            HorizontalDivider(color = pfLine())
                            Text("مفيش تسجيلات أذان متاحة في النسخة دي — التنبيه الصوتي باسم الصلاة هو اللي شغّال.",
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 12.sp, color = pfMuted())
                        }
                        available.forEach { sound ->
                            HorizontalDivider(color = pfLine())
                            AdhanPickRow(
                                label = sound.label, note = formatAdhanSeconds(sound.seconds),
                                selected = adhanChoice.sound == sound.id,
                                previewing = adhanPreviewId == sound.id,
                                onPreview = { if (adhanPreviewId == sound.id) actions.stopAdhanSound() else actions.previewAdhanSound(sound.id) },
                                onPick = { actions.haptic(); onAdhanChange(adhanChoice.copy(sound = sound.id)) }
                            )
                        }
                        if (afterDua != null) {
                            HorizontalDivider(color = pfLine())
                            AdhanPickRow(
                                label = afterDua.label, note = formatAdhanSeconds(afterDua.seconds) + " · يُسمَع بعد الأذان",
                                selected = false, previewing = adhanPreviewId == afterDua.id,
                                onPreview = { if (adhanPreviewId == afterDua.id) actions.stopAdhanSound() else actions.previewAdhanSound(afterDua.id) },
                                onPick = null
                            )
                        }
                    }
                    // Per-prayer distribution: "Same as all" unless this prayer has
                    // its own recording. Only sounds that apply to the prayer are offered.
                    if (adhanChoice.sound != AdhanSounds.ADHAN_NONE && available.isNotEmpty()) {
                        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PRAYER_ROWS.forEach { (k, lbl) ->
                                val applying = available.filter { AdhanSounds.appliesTo(it, k) }
                                if (applying.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pfInk())
                                    miniSeg(adhanChoice.perPrayer[k] ?: "same", { v ->
                                        actions.haptic()
                                        val per = adhanChoice.perPrayer.toMutableMap()
                                        if (v == "same") per.remove(k) else per[k] = v
                                        onAdhanChange(adhanChoice.copy(perPrayer = per))
                                    }, listOf(Triple("same", "نفس الكل", null)) + applying.map { Triple(it.id, it.shortLabel, null) })
                                }
                            }
                        }
                    }
                    Text("الأذان اختيار — التنبيه الصوتي باسم الصلاة هو الافتراضي، ومفيش تحديث هيشغّل تسجيل لوحده.",
                        Modifier.fillMaxWidth().padding(top = 8.dp), fontSize = 12.sp, color = pfMuted())
                }
            }
        }


        Column {
            label("هزاز الإشعارات", Modifier.padding(bottom = 8.dp))
            PfSegment(if (prefs.vibration) "on" else "off", { v -> actions.haptic(); onChange(prefs.copy(vibration = v == "on")) }, listOf(Triple("on", "مفعّل", null), Triple("off", "بدون هزاز", null)))
        }


        Column {
            // One line per reminder with its state as a word, and the three-way control opens on the line you tap.
            // The old shape repeated a segmented control on every row, so the sheet was a wall of pills and you could
            // not tell at a glance which reminders were on - the state was drawn, never stated.
            label("النصائح والتذكيرات الاختيارية", Modifier.padding(bottom = 8.dp))
            card {
                SMART_CAT_ROWS.forEachIndexed { i, (key, lbl, sub) ->
                    val value = prefs.smart[key] ?: "off"
                    val open = openSmart == key
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable { actions.haptic(); openSmart = if (open) null else key }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pfInk())
                                Text(sub, fontSize = 12.sp, color = mutedText)
                            }
                            // The state, in words, with the chevron that says the control is behind this line.
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    SMART_MODE_OPTIONS.firstOrNull { it.first == value }?.second ?: value,
                                    fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    color = if (value == "off") mutedText else (if (dark) p.brandLight else p.brand)
                                )
                                Icon(
                                    painterResource(if (open) R.drawable.lucide_chevron_up else R.drawable.lucide_chevron_down),
                                    null, Modifier.size(14.dp), tint = mutedText
                                )
                            }
                        }
                        if (open) miniSeg(value, { m -> actions.haptic(); onChange(prefs.withSmart(key, m)) }, SMART_MODE_OPTIONS)
                    }
                    if (i != SMART_CAT_ROWS.lastIndex) HorizontalDivider(color = pfLine())
                }
            }
        }

        Surface(shape = RoundedCornerShape(12.dp), color = if (dark) p.night else p.paper) {
            Text(
                "مواقيت الصلاة وتذكيراتك اللي ضبطتها بنفسك بتوصل دايماً. " + if (policy.enabled)
                    "النصائح والتذكيرات الاختيارية بتتوقف في ساعات الهدوء، وبحد أقصى ${policy.maxPerDay} في اليوم."
                else "النصائح الاختيارية موقوفة حالياً من إعدادات رفيق.",
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 12.sp, lineHeight = 20.sp, color = mutedText,
            )
        }

        Column {
            label("ساعات الهدوء للنصائح", Modifier.padding(bottom = 8.dp))
            PfSegment(if (prefs.quietHours.enabled == false) "off" else "on", { v -> actions.haptic(); onChange(prefs.withQuietEnabled(v == "on")) }, listOf(Triple("on", "مفعّلة", null), Triple("off", "مقفولة", null)))
            if (prefs.quietHours.enabled != false) {
                val qh = prefs.quietHours
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("من", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (dark) Color(0xFFCBD5E1) else Color(0xFF475569))
                        TimeField(qh.from ?: "23:00") { timeEdit = "from" }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("لحد", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (dark) Color(0xFFCBD5E1) else Color(0xFF475569))
                        TimeField(qh.to ?: "06:30") { timeEdit = "to" }
                    }
                }
            }
        }

        if (isNative) {
            Surface(shape = RoundedCornerShape(12.dp), color = if (dark) p.night else p.paper) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("لو موبايلك على «عدم الإزعاج»، أندرويد بيكتم تنبيه الصلاة زي أي إشعار. افتح إعدادات الإشعارات واختار قناة الصلاة وفعّل «تجاوز عدم الإزعاج» (الاسم بيختلف حسب الموبايل).", fontSize = 12.sp, lineHeight = 20.sp, color = mutedText)
                    Box(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).background(p.brand).clickable { actions.openNotifSettings() }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text("افتح إعدادات الإشعارات", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        Column {
            label("تذكيرات الوثائق والخدمات اللي ضبطتها", Modifier.padding(bottom = 8.dp))
            PfSegment(if (prefs.family && prefs.general) "on" else "off", { v -> actions.haptic(); onChange(prefs.withReminderToggles(v == "on")) }, listOf(Triple("on", "شغّالة", null), Triple("off", "متوقفة", null)))
        }

        Column {
            label("تنبيه قبل انتهاء الاشتراك (اختياري)", Modifier.padding(bottom = 8.dp))
            PfSegment(if (prefs.renewalReminders) "on" else "off", { v -> actions.haptic(); onChange(prefs.copy(renewalReminders = v == "on")) }, listOf(Triple("on", "شغّال", null), Triple("off", "متوقف", null)))
        }

        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.brand).let { if (testBusy) it else it.clickable { actions.testNotification() } }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(if (testBusy) "جاري الاختبار..." else "جرّب تنبيه الصلاة بعد 5 ثواني", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (testBusy) Color.White.copy(alpha = 0.6f) else Color.White)
        }
        if (message.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(12.dp), color = if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash.copy(alpha = 0.7f)) {
                Text(message, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.nile)
            }
        }
    }

    timeEdit?.let { which ->
        TimeDialog(if (which == "from") "من" else "لحد", if (which == "from") prefs.quietHours.from ?: "23:00" else prefs.quietHours.to ?: "06:30",
            onDone = { v -> onChange(if (which == "from") prefs.withQuietTime(from = v) else prefs.withQuietTime(to = v)); timeEdit = null },
            onDismiss = { timeEdit = null })
    }
}


