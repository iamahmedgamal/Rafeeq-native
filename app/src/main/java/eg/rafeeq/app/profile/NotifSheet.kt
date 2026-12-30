@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package eg.rafeeq.app.profile

import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.i18n.HomeProfileChrome


import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.selectedOnFill
import eg.rafeeq.app.ui.theme.selectedText
import org.json.JSONObject
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.subtleText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/* Notification sheet (App.jsx 643-730). Device work (audio preview, settings intent, test notification) is behind NotifActions. */

// Getters, not stored vals (build review, 25 Dec, and the same fix HomeTime needed): these six lists carry
// HomeProfileChrome.tr() calls, and a top-level val is built once when the file is first touched - so every
// label here stayed in the language the process started in, whatever the person chose afterwards.
val ADHAN_STYLE_OPTIONS: List<Pair<String, String>> get() = listOf("voice" to HomeProfileChrome.tr("تنبيه صوتي باسم الصلاة"), "silent" to HomeProfileChrome.tr("تنبيه صامت"))
val PRAYER_ROWS: List<Pair<String, String>> get() = eg.rafeeq.app.worship.Prayers.KEYS.map { it to HomeProfileChrome.tr(eg.rafeeq.app.worship.Prayers.ARABIC.getValue(it)) }
val PRAYER_MODE_OPTIONS: List<Pair<String, String>> get() = listOf("adhan" to HomeProfileChrome.tr("صوت"), "silent" to HomeProfileChrome.tr("صامت"), "off" to HomeProfileChrome.tr("إيقاف"))
/** HEALTH_FEATURES is false on this build, so the family advice row is not offered. */
val SMART_CAT_ROWS: List<Triple<String, String, String>> get() = listOf(
    Triple("smartAdhkar", HomeProfileChrome.tr("أذكار الصباح والمساء والنوم والجمعة"), HomeProfileChrome.tr("تذكير يومي بأذكار الصباح والمساء والنوم وسورة الكهف")),
    Triple("smartFasting", HomeProfileChrome.tr("صيام الاثنين والخميس والأيام البيض"), HomeProfileChrome.tr("تذكير ليلة الصيام بفضل صيام التطوع")),
    Triple("smartServices", HomeProfileChrome.tr("تذكيرات المصالح والفواتير والخدمات"), HomeProfileChrome.tr("قراءة العداد وتجديد الأوراق الرسمية")),
    Triple("smartGeneral", HomeProfileChrome.tr("إشعارات عامة وتربوية ودينية"), HomeProfileChrome.tr("رسائل تحفيزية وأدعية مختارة من رفيق")),
)
val SMART_MODE_OPTIONS: List<Triple<String, String, Int>> get() = listOf(
    Triple("sound", HomeProfileChrome.tr("بصوت"), R.drawable.rf_prayer_volume_2),
    Triple("silent", HomeProfileChrome.tr("صامت"), R.drawable.rf_bell_off),
    Triple("off", HomeProfileChrome.tr("إيقاف"), R.drawable.rf_ban),
)

object NotifCopy {
    val SILENT get() = HomeProfileChrome.tr("الوضع صامت حالياً.")
    val AUDIO_FAIL get() = HomeProfileChrome.tr("مقدرناش نشغّل الصوت. اتأكد إن صوت الموبايل مرفوع.")
    val TONE_OK get() = HomeProfileChrome.tr("تم تشغيل نغمة الإشعار")
    val TONE_FAIL get() = HomeProfileChrome.tr("مقدرناش نشغّل الصوت. اتأكد إن صوت الموبايل مرفوع.")
    val PREPARING get() = HomeProfileChrome.tr("جارٍ تجهيز إشعار تجريبي...")
    val TEST_FAIL get() = HomeProfileChrome.tr("فشل الاختبار: ")
    val FALLBACK get() = HomeProfileChrome.tr("حاول مرة أخرى.")
    val NO_SCHEDULE get() = HomeProfileChrome.tr("تعذر جدولة الإشعار.")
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
    Text(text, modifier, fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = pfMuted())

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
            .then(if (onPick != null) Modifier.semantics { this.selected = selected }.clickable(role = Role.RadioButton) { onPick() } else Modifier)
            .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selected) Icon(painterResource(R.drawable.rf_check), contentDescription = HomeProfileChrome.tr("مختار"), modifier = Modifier.size(16.dp), tint = if (LocalIsDark.current) LocalRafeeq.current.mint else LocalRafeeq.current.selectedText)
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, color = pfInk())
                Text(note, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = pfMuted())
            }
        }
        if (onPreview != null) Text(
            if (previewing) HomeProfileChrome.tr("إيقاف") else HomeProfileChrome.tr("اسمع"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
            color = if (LocalIsDark.current) LocalRafeeq.current.mint else LocalRafeeq.current.selectedText,
            modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).clip(RoundedCornerShape(RafeeqRadius.small)).clickable(role = Role.Button) { onPreview() }.padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm)
        )
    }
}

/** Small three-way pill used inside the prayer and advice rows. */
@Composable private fun miniSeg(value: String, onChange: (String) -> Unit, options: List<Triple<String, String, Int?>>) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    // A state is a tint, an action is a fill: the chosen segment takes the selected family on a quiet track, so a
    // row of these reads as five settings rather than five buttons.
    FlowRow(Modifier.clip(RoundedCornerShape(RafeeqRadius.control)).background(if (dark) p.night else p.line.copy(alpha = 0.45f)).padding(2.dp), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
        options.forEach { (k, l, ic) ->
            val sel = value == k
            Row(Modifier.heightIn(min = 48.dp).semantics { selected = sel }.clip(RoundedCornerShape(50)).background(if (sel) (if (dark) p.night2 else p.selectedOnFill) else Color.Transparent).clickable(role = Role.RadioButton) { onChange(k) }.padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm),
                verticalAlignment = Alignment.CenterVertically) {
                if (ic != null) { Icon(painterResource(ic), null, Modifier.size(16.dp), tint = if (sel) (if (dark) p.mint else p.selectedText) else p.mutedText); Spacer(Modifier.width(RafeeqSpacing.xs)) }
                Text(l, fontSize = RafeeqType.caption, fontWeight = if (sel) FontWeight.ExtraBold else FontWeight.SemiBold, color = if (sel) (if (dark) p.mint else p.selectedText) else p.mutedText, maxLines = 1)
            }
        }
    }
}

@Composable private fun card(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(RafeeqRadius.row), color = Color.Transparent, border = BorderStroke(1.dp, pfLine())) { Column(content = content) }
}

@Composable private fun TimeField(value: String, onClick: () -> Unit) {
    val dark = LocalIsDark.current
    Surface(shape = RoundedCornerShape(RafeeqRadius.small), color = eg.rafeeq.app.ui.theme.rafeeqCard(), border = BorderStroke(1.dp, pfLine())) {
        Text(value, Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).clickable(role = Role.Button, onClick = onClick).padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
            color = pfInk(), style = TextStyle(textDirection = TextDirection.Ltr), textAlign = TextAlign.Center)
    }
}

@Composable private fun TimeDialog(title: String, initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var hh by remember { mutableStateOf(initial.substringBefore(":").padStart(2, '0')) }
    var mm by remember { mutableStateOf(initial.substringAfter(":", "00").padStart(2, '0')) }
    val ok = Regex("^([01]\\d|2[0-3])$").matches(hh) && Regex("^[0-5]\\d$").matches(mm)
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(RafeeqRadius.card), color = pfCard()) {
            // The buttons are the last row and must not sit under the system bar (Muse, 22 Dec): the row is
            // inside the dialog's own inset padding, 16dp under it, and both controls are the kit's 50dp.
            Column(
                Modifier.navigationBarsPadding().padding(RafeeqSpacing.lg).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
            ) {
                Text(title, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = pfInk())
                Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(hh, { input -> hh = input.map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.filter { c -> c in '0'..'9' }.joinToString("").take(2) }, Modifier.width(88.dp), singleLine = true, label = { Text(HomeProfileChrome.tr("ساعة")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), textStyle = TextStyle(textDirection = TextDirection.Ltr), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                    Text(":", fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = pfInk())
                    OutlinedTextField(mm, { input -> mm = input.map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.filter { c -> c in '0'..'9' }.joinToString("").take(2) }, Modifier.width(88.dp), singleLine = true, label = { Text(HomeProfileChrome.tr("دقيقة")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), textStyle = TextStyle(textDirection = TextDirection.Ltr), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    eg.rafeeq.app.ui.kit.RfAction(HomeProfileChrome.tr("إلغاء"), { onDismiss() }, Modifier.weight(1f), family = eg.rafeeq.app.ui.kit.RfActionFamily.Secondary)
                    RfButton(HomeProfileChrome.tr("حفظ"), { onDone("$hh:$mm") }, Modifier.weight(1f), enabled = ok)
                }
            }
        }
    }
}

/**
 * Body of the HomeProfileChrome.tr("تنبيهات الصلاة") sheet. [remote] is the cached remote audio config; only `disabledTones` is read here.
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
    /** What the last scheduling pass wrote, one line (AdhanScheduleStatus). Empty when nothing was written yet. */
    adhanStatus: String = "",
) {
    val p = LocalRafeeq.current; val dark = LocalIsDark.current
    var timeEdit by rememberSaveable { mutableStateOf<String?>(null) }
    var openSmart by rememberSaveable { mutableStateOf<String?>(null) }
    // remember, not rememberSaveable (21 Dec, Muse): NotifPrefs is not Parcelable; it is a 6-second undo
    // snapshot, so losing it on rotation costs nothing.
    var undoPrefs by remember { mutableStateOf<NotifPrefs?>(null) }
    var undoMessage by rememberSaveable { mutableStateOf("") }
    // The undo line is a few seconds, not a dialog: quiet control, loud confirmation, then it goes.
    LaunchedEffect(undoPrefs) { if (undoPrefs != null) { kotlinx.coroutines.delay(6000); undoPrefs = null } }
    val mutedText = pfMuted()
    val disabledTones = remember(remote) { remote?.optJSONArray("disabledTones")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList() }

    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.lg)) {
        // Said here because this is where the switches are: an alarm that arrives late, or one that was never set,
        // looks identical to a working one from the outside.
        if (alarmNote.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.small)).background(if (dark) p.night else p.paper)
                    .then(if (onFixAlarms != null) Modifier.clickable(role = Role.Button) { actions.haptic(); onFixAlarms() } else Modifier)
                    .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.rf_alarm_clock), null, Modifier.size(16.dp), tint = mutedText)
                Text(alarmNote, Modifier.weight(1f), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.SemiBold, color = pfInk())
            }
        }
        Column {
            Row(Modifier.fillMaxWidth().padding(bottom = RafeeqSpacing.sm), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                label(HomeProfileChrome.tr("كل صلاة"))
                // A quiet tonal chip, not a red one: muting is reversible, and red is destructive and failure now.
                // It also states the condition instead of firing one way, so it never argues with the five rows
                // underneath it that already spell out each prayer's state.
                val audible = prefs.anyPrayerAudible()
                Row(
                    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.small)).background(if (dark) p.night else p.paper)
                        .clickable(role = Role.Button) {
                            actions.haptic()
                            undoPrefs = prefs
                            undoMessage = if (audible) HomeProfileChrome.tr("اتكتمت كل الصلوات.") else HomeProfileChrome.tr("اتشغّلت كل الصلوات.")
                            onChange(if (audible) prefs.withAllPrayersOff() else prefs.withAllPrayersOn())
                        }
                        .padding(horizontal = 12.dp, vertical = RafeeqSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)
                ) {
                    Icon(
                        painterResource(if (audible) R.drawable.rf_bell_off else R.drawable.rf_prayer_volume_2),
                        null, Modifier.size(16.dp), tint = mutedText
                    )
                    Text(
                        if (audible) HomeProfileChrome.tr("كتم الكل") else HomeProfileChrome.tr("تشغيل الكل"),
                        fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pfInk(), maxLines = 1
                    )
                }
            }
            card {
                PRAYER_ROWS.forEachIndexed { i, (k, lbl) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(lbl, fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = pfInk())
                        miniSeg(prefs.prayers[k] ?: "adhan", { m -> actions.haptic(); onChange(prefs.withPrayer(k, m)) }, PRAYER_MODE_OPTIONS.map { Triple(it.first, it.second, null) })
                    }
                    if (i != PRAYER_ROWS.lastIndex) HorizontalDivider(color = pfLine())
                }
            }
            // One line of confirmation with an undo: the control is quiet, the confirmation is not.
            undoPrefs?.let { before ->
                Row(
                    Modifier.fillMaxWidth().padding(top = RafeeqSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(undoMessage, Modifier.weight(1f), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = mutedText)
                    Text(
                        HomeProfileChrome.tr("تراجع"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.selectedText,
                        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).clickable(role = Role.Button) { actions.haptic(); onChange(before); undoPrefs = null }.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Column {
            label(HomeProfileChrome.tr("نمط التنبيه"), Modifier.padding(bottom = RafeeqSpacing.sm))
            // The preview belongs inside the control it previews. A pill beside the track is the same defect as a
            // pill on the heading, one size smaller, so «اسمع» is the track's trailing segment: after a hairline,
            // in plain ink, never in the selected fill, because it is a thing to press and not a state.
            PfSegment(prefs.adhanStyle, { v -> actions.haptic(); onChange(prefs.copy(adhanStyle = v)) }, ADHAN_STYLE_OPTIONS.map { Triple(it.first, it.second, null) }) {
                Row(Modifier.heightIn(min = eg.rafeeq.app.ui.fusion.FusionTokens.minTarget).clip(RoundedCornerShape(RafeeqRadius.control)).clickable(role = Role.Button) { if (previewPlaying) actions.stopAdhan() else actions.previewAdhan() }.padding(horizontal = 12.dp, vertical = RafeeqSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.rf_prayer_volume_2), null, Modifier.size(16.dp), tint = pfInk())
                    Spacer(Modifier.width(8.dp))
                    Text(if (previewPlaying) HomeProfileChrome.tr("إيقاف") else HomeProfileChrome.tr("اسمع"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pfInk(), maxLines = 1)
                }
            }
            // Recorded adhan (AdhanPicker.jsx, dec10 37ab3776): one recording for
            // every prayer, or a different one per prayer. The first row is the
            // app's own voice announcement — the default, because an adhan is
            // opt-in and no update switches a recording on by itself. A row is
            // offered ONLY when its recording is actually bundled in this build
            // (the React HEAD-probe rule, via a raw-resource lookup here).
            // The truth about scheduling, in the same sheet that promises the adhan: when the plan was last
            // written, how many alarms it holds, and how many of them carry a recording. Silence was the only
            // evidence before, and silence is indistinguishable from a phone that scheduled nothing.
            if (adhanStatus.isNotBlank()) {
                Text(
                    adhanStatus,
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = p.mutedText,
                    modifier = Modifier.padding(top = RafeeqSpacing.sm),
                )
            }
            if (prefs.adhanStyle != "silent") {
                val available = AdhanSounds.availableSounds(rawExists)
                val afterDua = AdhanSounds.availableAfterDua(rawExists)
                Column(Modifier.padding(top = RafeeqSpacing.md)) {
                    label(HomeProfileChrome.tr("تسجيل الأذان"), Modifier.padding(bottom = RafeeqSpacing.sm))
                    card {
                        AdhanPickRow(
                            label = HomeProfileChrome.tr("التنبيه الصوتي باسم الصلاة"), note = HomeProfileChrome.tr("الافتراضي"),
                            selected = adhanChoice.sound == AdhanSounds.ADHAN_NONE,
                            previewing = false, onPreview = null,
                            onPick = { actions.haptic(); onAdhanChange(adhanChoice.copy(sound = AdhanSounds.ADHAN_NONE)) }
                        )
                        if (available.isEmpty()) {
                            HorizontalDivider(color = pfLine())
                            Text(HomeProfileChrome.tr("مفيش تسجيلات أذان متاحة — التنبيه الصوتي باسم الصلاة هو اللي شغّال."),
                                Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm), fontSize = RafeeqType.caption, color = pfMuted())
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
                                label = afterDua.label, note = formatAdhanSeconds(afterDua.seconds) + HomeProfileChrome.tr(" · يُسمَع بعد الأذان"),
                                selected = false, previewing = adhanPreviewId == afterDua.id,
                                onPreview = { if (adhanPreviewId == afterDua.id) actions.stopAdhanSound() else actions.previewAdhanSound(afterDua.id) },
                                onPick = null
                            )
                        }
                    }
                    // Per-prayer distribution: "Same as all" unless this prayer has
                    // its own recording. Only sounds that apply to the prayer are offered.
                    if (adhanChoice.sound != AdhanSounds.ADHAN_NONE && available.isNotEmpty()) {
                        Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PRAYER_ROWS.forEach { (k, lbl) ->
                                val applying = available.filter { AdhanSounds.appliesTo(it, k) }
                                if (applying.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(lbl, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pfInk())
                                    miniSeg(adhanChoice.perPrayer[k] ?: "same", { v ->
                                        actions.haptic()
                                        val per = adhanChoice.perPrayer.toMutableMap()
                                        if (v == "same") per.remove(k) else per[k] = v
                                        onAdhanChange(adhanChoice.copy(perPrayer = per))
                                    }, listOf(Triple("same", HomeProfileChrome.tr("نفس الكل"), null)) + applying.map { Triple(it.id, HomeProfileChrome.tr(it.shortLabel), null) })
                                }
                            }
                        }
                    }
                }
            }
        }


        Column {
            label(HomeProfileChrome.tr("هزاز الإشعارات"), Modifier.padding(bottom = RafeeqSpacing.sm))
            PfSegment(if (prefs.vibration) "on" else "off", { v -> actions.haptic(); onChange(prefs.copy(vibration = v == "on")) }, listOf(Triple("on", HomeProfileChrome.tr("مفعّل"), null), Triple("off", HomeProfileChrome.tr("بدون هزاز"), null)))
        }


        Column {
            // One line per reminder with its state as a word, and the three-way control opens on the line you tap.
            // The old shape repeated a segmented control on every row, so the sheet was a wall of pills and you could
            // not tell at a glance which reminders were on - the state was drawn, never stated.
            label(HomeProfileChrome.tr("النصائح والتذكيرات الاختيارية"), Modifier.padding(bottom = RafeeqSpacing.sm))
            card {
                SMART_CAT_ROWS.forEachIndexed { i, (key, lbl, sub) ->
                    val value = prefs.smart[key] ?: "off"
                    val open = openSmart == key
                    Column(
                        Modifier.fillMaxWidth()
                            .semantics { stateDescription = HomeProfileChrome.tr(if (open) "مفتوح" else "مقفول") }
                            .clickable(role = Role.Button) { actions.haptic(); openSmart = if (open) null else key }
                            .padding(horizontal = RafeeqSpacing.md, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = RafeeqSpacing.sm)) {
                                Text(lbl, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pfInk())
                                Text(sub, fontSize = RafeeqType.caption, color = mutedText)
                            }
                            // The state, in words, with the chevron that says the control is behind this line.
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                                Text(
                                    SMART_MODE_OPTIONS.firstOrNull { it.first == value }?.second ?: value,
                                    fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold,
                                    color = if (value == "off") mutedText else (if (dark) p.brandLight else p.brand)
                                )
                                Icon(
                                    painterResource(if (open) R.drawable.rf_chevron_up else R.drawable.rf_chevron_down),
                                    null, Modifier.size(16.dp), tint = mutedText
                                )
                            }
                        }
                        if (open) miniSeg(value, { m -> actions.haptic(); onChange(prefs.withSmart(key, m)) }, SMART_MODE_OPTIONS)
                    }
                    if (i != SMART_CAT_ROWS.lastIndex) HorizontalDivider(color = pfLine())
                }
            }
        }

        Surface(shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control), color = if (dark) p.night else p.paper) {
            Text(
                HomeProfileChrome.tr("مواقيت الصلاة وتذكيراتك اللي ضبطتها بنفسك بتوصل طول ما الإشعارات مسموحة والتطبيق مش موقّف من إعدادات الموبايل. ") + if (policy.enabled)
                    HomeProfileChrome.tr("النصائح والتذكيرات الاختيارية بتتوقف في ساعات الهدوء، وبحد أقصى {policy_maxPerDay} في اليوم.", mapOf("policy_maxPerDay" to (policy.maxPerDay)))
                else HomeProfileChrome.tr("النصائح الاختيارية موقوفة حالياً من إعدادات رفيق."),
                Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = mutedText,
            )
        }

        Column {
            label(HomeProfileChrome.tr("ساعات الهدوء للنصائح"), Modifier.padding(bottom = RafeeqSpacing.sm))
            PfSegment(if (prefs.quietHours.enabled == false) "off" else "on", { v -> actions.haptic(); onChange(prefs.withQuietEnabled(v == "on")) }, listOf(Triple("on", HomeProfileChrome.tr("مفعّلة"), null), Triple("off", HomeProfileChrome.tr("مقفولة"), null)))
            if (prefs.quietHours.enabled != false) {
                val qh = prefs.quietHours
                Row(Modifier.fillMaxWidth().padding(top = RafeeqSpacing.sm), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(HomeProfileChrome.tr("من"), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = if (dark) p.subtleText else p.mutedText)
                        TimeField(qh.from ?: "23:00") { timeEdit = "from" }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(HomeProfileChrome.tr("لحد"), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = if (dark) p.subtleText else p.mutedText)
                        TimeField(qh.to ?: "06:30") { timeEdit = "to" }
                    }
                }
            }
        }

        if (isNative) {
            val diagCtx = androidx.compose.ui.platform.LocalContext.current
            var diag by remember(diagCtx) { mutableStateOf(NotifDiagnostics.readDevice(diagCtx)) }
            // Every line here is changed in the system settings, so coming back to the window reads them again.
            val diagView = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.DisposableEffect(diagView) {
                val onFocus = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
                    if (focused) diag = NotifDiagnostics.readDevice(diagCtx)
                }
                diagView.viewTreeObserver.addOnWindowFocusChangeListener(onFocus)
                onDispose { diagView.viewTreeObserver.removeOnWindowFocusChangeListener(onFocus) }
            }
            Surface(shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control), color = if (dark) p.night else p.paper) {
                Column(Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        HomeProfileChrome.tr(if (diag.allHealthy) "حالة وصول الإشعارات: ممتازة" else "تشخيص وصول الإشعارات"),
                        fontSize = RafeeqType.label, fontWeight = FontWeight.Bold,
                        color = if (diag.allHealthy) p.brandText else (if (dark) p.paper else p.ink),
                    )
                    NotifDiagnostics.checks(diag).forEach { c ->
                        val status = HomeProfileChrome.tr(if (c.ok) "شغّال" else "محتاج ضبط")
                        Text(
                            HomeProfileChrome.tr("{item}: {status}", mapOf("item" to HomeProfileChrome.tr(c.titleKey), "status" to status)),
                            fontSize = RafeeqType.caption,
                            color = if (c.ok) p.brandText else p.mutedText,
                        )
                    }
                    // An autostart gate stays closed even when Android's own battery answer is fine, so those phones
                    // always see the way to it.
                    if (!diag.ignoringBatteryOptimizations || eg.rafeeq.app.core.BackgroundSettings.hasAutostartGate(diag.manufacturer)) {
                        Text(
                            HomeProfileChrome.tr(NotifDiagnostics.oemGuidanceKey(diag.manufacturer)),
                            fontSize = RafeeqType.caption,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                            color = p.mutedText,
                        )
                        Box(
                            Modifier.padding(top = 4.dp).heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(RafeeqRadius.control))
                                .background(if (dark) p.nightLine else p.mintWash)
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                    eg.rafeeq.app.core.BackgroundSettings.open(diagCtx, diag.manufacturer)
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(HomeProfileChrome.tr("إعدادات البطارية للتطبيقات"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.brandText)
                        }
                    }
                }
            }
        }

        if (isNative) {
            Surface(shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control), color = if (dark) p.night else p.paper) {
                Column(Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm)) {
                    Text(HomeProfileChrome.tr("لو موبايلك على «عدم الإزعاج»، أندرويد بيكتم تنبيه الصلاة زي أي إشعار. افتح إعدادات الإشعارات واختار قناة الصلاة وفعّل «تجاوز عدم الإزعاج» (الاسم بيختلف حسب الموبايل)."), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = mutedText)
                    Box(Modifier.padding(top = RafeeqSpacing.sm).heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(p.brand).clickable(role = Role.Button) { actions.openNotifSettings() }.padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm), contentAlignment = Alignment.Center) {
                        Text(HomeProfileChrome.tr("افتح إعدادات الإشعارات"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = p.paper)
                    }
                }
            }
        }

        Column {
            label(HomeProfileChrome.tr("تذكيرات الوثائق والخدمات اللي ضبطتها"), Modifier.padding(bottom = RafeeqSpacing.sm))
            PfSegment(if (prefs.family && prefs.general) "on" else "off", { v -> actions.haptic(); onChange(prefs.withReminderToggles(v == "on")) }, listOf(Triple("on", HomeProfileChrome.tr("شغّالة"), null), Triple("off", HomeProfileChrome.tr("متوقفة"), null)))
        }

        Column {
            label(HomeProfileChrome.tr("تنبيه قبل انتهاء الاشتراك (اختياري)"), Modifier.padding(bottom = RafeeqSpacing.sm))
            PfSegment(if (prefs.renewalReminders) "on" else "off", { v -> actions.haptic(); onChange(prefs.copy(renewalReminders = v == "on")) }, listOf(Triple("on", HomeProfileChrome.tr("شغّال"), null), Triple("off", HomeProfileChrome.tr("متوقف"), null)))
        }

        Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(RoundedCornerShape(RafeeqRadius.control)).background(p.brand).clickable(enabled = !testBusy, role = Role.Button) { actions.testNotification() }.padding(vertical = RafeeqSpacing.md), contentAlignment = Alignment.Center) {
            Text(if (testBusy) HomeProfileChrome.tr("جارٍ الاختبار...") else HomeProfileChrome.tr("جرّب تنبيه الصلاة بعد 5 ثواني"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = if (testBusy) p.paper.copy(alpha = 0.6f) else p.paper)
        }
        if (message.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control), color = if (dark) p.brand.copy(alpha = 0.15f) else p.mintWash.copy(alpha = 0.7f)) {
                Text(message, Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) p.mint else p.nile)
            }
        }
    }

    timeEdit?.let { which ->
        TimeDialog(if (which == "from") HomeProfileChrome.tr("من") else HomeProfileChrome.tr("لحد"), if (which == "from") prefs.quietHours.from ?: "23:00" else prefs.quietHours.to ?: "06:30",
            onDone = { v -> onChange(if (which == "from") prefs.withQuietTime(from = v) else prefs.withQuietTime(to = v)); timeEdit = null },
            onDismiss = { timeEdit = null })
    }
}


