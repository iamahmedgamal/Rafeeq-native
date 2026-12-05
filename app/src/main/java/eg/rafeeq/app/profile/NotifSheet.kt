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
import eg.rafeeq.app.worship.Adhan
import org.json.JSONObject

/* Notification sheet (App.jsx 643-730). Device work (audio preview, settings intent, test notification) is behind NotifActions. */

val ADHAN_STYLE_OPTIONS = listOf("voice" to "تنبيه صوتي باسم الصلاة", "silent" to "تنبيه صامت")
val APP_TONE_OPTIONS = listOf(
    "tone1" to "نغمة رفيق (رسالة)", "tone2" to "نغمة خفيفة", "tone3" to "نغمة تنبيه", "tone4" to "نغمة ناعمة",
    "tone5" to "نغمة ودّية", "tone6" to "نغمة دافئة (جديدة)", "default" to "النغمة الافتراضية للموبايل",
)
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
    const val ADHAN_PREPARING = "جاري تجهيز الأذان…"
}

interface NotifActions {
    fun previewAdhan() {}
    fun stopAdhan() {}
    fun previewTone(id: String) {}
    fun openNotifSettings() {}
    fun testNotification() {}
    fun haptic() {}
}

object NoNotifActions : NotifActions

@Composable private fun label(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pfMuted())

@Composable private fun mintButton(text: String, icon: Int, onClick: () -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(painterResource(icon), null, Modifier.size(13.dp), tint = if (dark) p.mint else p.brand)
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.brand, maxLines = 1)
    }
}

/** Small three-way pill used inside the prayer and advice rows. */
@Composable private fun miniSeg(value: String, onChange: (String) -> Unit, options: List<Triple<String, String, Int?>>) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(if (dark) p.night else p.paper).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (k, l, ic) ->
            val sel = value == k
            Row(Modifier.clip(RoundedCornerShape(8.dp)).background(if (sel) (if (dark) p.night2 else Color.White) else Color.Transparent).clickable { onChange(k) }.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (ic != null) { Icon(painterResource(ic), null, Modifier.size(12.dp), tint = if (sel) (if (dark) p.brandLight else p.brand) else (if (dark) Color(0xFF94A3B8) else Color(0xFF475569))); Spacer(Modifier.width(4.dp)) }
                Text(l, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) (if (dark) p.brandLight else p.brand) else (if (dark) Color(0xFF94A3B8) else Color(0xFF475569)), maxLines = 1)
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
 * Body of the "تنبيهات الصلاة والنغمات" sheet. [remote] is the cached remote audio config; only `disabledTones` is read here.
 * [message] is the sheet's status line (preview result or test-notification result).
 */
@Composable
fun NotifSheetBody(
    prefs: NotifPrefs, policy: AdvicePolicy, remote: JSONObject?, message: String, previewPlaying: Boolean, testBusy: Boolean,
    onChange: (NotifPrefs) -> Unit, actions: NotifActions = NoNotifActions, isNative: Boolean = true,
) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    var timeEdit by remember { mutableStateOf<String?>(null) }
    val mutedText = pfMuted()
    val disabledTones = remember(remote) { remote?.optJSONArray("disabledTones")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList() }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                label("كل صلاة")
                Row(Modifier.clip(RoundedCornerShape(8.dp)).background(if (dark) Color(0x664C0519) else Color(0xFFFFF1F2)).clickable { actions.haptic(); onChange(prefs.withAllPrayersOff()) }.padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("كتم الكل", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (dark) Color(0xFFFDA4AF) else Color(0xFFBE123C), maxLines = 1)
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
        }

        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                label("نمط التنبيه")
                mintButton(if (previewPlaying) "إيقاف" else "اسمع", R.drawable.lucide_volume_2) {
                    if (previewPlaying) actions.stopAdhan() else actions.previewAdhan()
                }
            }
            PfSegment(prefs.adhanStyle, { v -> actions.haptic(); onChange(prefs.copy(adhanStyle = v)) }, ADHAN_STYLE_OPTIONS.map { Triple(it.first, it.second, null) })
        }

        Column {
            label("الأذان", Modifier.padding(bottom = 8.dp))
            card {
                adhanRow("تنبيه قصير", "نغمة قصيرة عند دخول الوقت، بدون أذان", !Adhan.isRecording(prefs.muezzin)) {
                    actions.haptic(); onChange(prefs.copy(muezzin = Adhan.CHIME_ONLY))
                }
                HorizontalDivider(color = pfLine())
                adhanRow(Adhan.RECORDING.name, "تسجيل أذان كامل · رخصة CC0 مفتوحة", Adhan.isRecording(prefs.muezzin)) {
                    actions.haptic(); onChange(prefs.copy(muezzin = Adhan.RECORDING.id))
                }
            }
        }

        Column {
            label("هزاز الإشعارات", Modifier.padding(bottom = 8.dp))
            PfSegment(if (prefs.vibration) "on" else "off", { v -> actions.haptic(); onChange(prefs.copy(vibration = v == "on")) }, listOf(Triple("on", "مفعّل", null), Triple("off", "بدون هزاز", null)))
        }

        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                label("نغمة التذكيرات والرسائل")
                if (prefs.appTone != "default") mintButton("اسمع", R.drawable.lucide_volume_2) { actions.previewTone(prefs.appTone) }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                APP_TONE_OPTIONS.filter { it.first !in disabledTones || it.first == "default" }.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { (id, lbl) ->
                            val sel = prefs.appTone == id
                            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) p.brand else (if (dark) p.night else p.paper)).clickable { actions.haptic(); onChange(prefs.copy(appTone = id)); if (id != "default") actions.previewTone(id) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                                Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.White else (if (dark) Color(0xFFCBD5E1) else Color(0xFF475569)), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        Column {
            label("النصائح والتذكيرات الاختيارية (بصوت / صامت / إيقاف)", Modifier.padding(bottom = 8.dp))
            card {
                SMART_CAT_ROWS.forEachIndexed { i, (key, lbl, sub) ->
                    // At 320dp the three tone buttons left the label a column of single letters, so the label
                    // takes its own row there and the buttons sit under it. At 411dp the legacy single row stays.
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                        val narrow = maxWidth < 360.dp
                        val labelBlock: @Composable (Modifier) -> Unit = { m ->
                            Column(m) {
                                Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pfInk())
                                Text(sub, fontSize = 12.sp, color = mutedText)
                            }
                        }
                        val seg: @Composable () -> Unit = {
                            miniSeg(prefs.smart[key] ?: "off", { m -> actions.haptic(); onChange(prefs.withSmart(key, m)) }, SMART_MODE_OPTIONS)
                        }
                        if (narrow) {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                labelBlock(Modifier.fillMaxWidth())
                                seg()
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                labelBlock(Modifier.weight(1f).padding(end = 8.dp))
                                seg()
                            }
                        }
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
                    Text("لو موبايلك على «عدم الإزعاج»، أندرويد بيكتم أذان رفيق زي أي إشعار. افتح إعدادات الإشعارات واختار قناة الصلاة وفعّل «تجاوز عدم الإزعاج» (الاسم بيختلف حسب الموبايل).", fontSize = 12.sp, lineHeight = 20.sp, color = mutedText)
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

/** One choice in the adhan row: a title, what it means, and a tick on the one in use. */
@Composable private fun adhanRow(title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = pfInk())
            Text(sub, fontSize = 11.sp, lineHeight = 17.sp, color = pfMuted())
        }
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(9.dp)).background(if (selected) p.brand else Color.Transparent)
            .then(if (selected) Modifier else Modifier.border(1.5.dp, pfLine(), RoundedCornerShape(9.dp))),
            contentAlignment = Alignment.Center) {
            if (selected) Icon(painterResource(R.drawable.lucide_check), null, Modifier.size(12.dp), tint = Color.White)
        }
    }
}
