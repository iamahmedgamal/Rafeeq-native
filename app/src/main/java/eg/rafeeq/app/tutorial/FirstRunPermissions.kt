package eg.rafeeq.app.tutorial

import eg.rafeeq.app.ui.theme.RafeeqType
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import eg.rafeeq.app.R
import eg.rafeeq.app.core.PermState
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * The copy of the first-run permissions screen, legacy components/FirstRunPermissions.jsx.
 *
 * Legacy's notes promise «تنبيه الأذان» in two places. There is no adhan feature in this build and the notification
 * sound is the phone's own, so both notes say «تنبيه الصلاة» instead. Everything else is legacy's wording, byte for
 * byte, including «تقدر تتخطّي وترجع لهم في أي وقت من «حسابي»».
 */
object PermsCopy {
    const val welcomeTitle = "أهلًا بيك في رفيق"
    const val welcomeValue = "صلاتك وخدماتك ومواصلاتك في مكان واحد."
    const val welcomeNote = "خطوتين سريعين للضبط عشان المواقيت والتنبيهات تشتغل صح. ولو تخطيت دلوقتي، هنطلب كل إذن لوحده لما تحتاجه فعلًا."
    const val setupPerms = "ظبط الأذونات"
    const val title = "أذونات رفيق"
    const val intro = "شوية ضبط سريع عشان الخدمات المهمة تشتغل صح. تقدر تتخطّي وترجع لهم في أي وقت من «حسابي»."
    const val locationTitle = "الموقع (GPS)"
    // A getter (main, 24 Dec): same class-load problem as the other five.
    val locationNote: String get() = HomeProfileChrome.tr("عشان مواقيت الصلاة والطقس تتظبط على مكانك بالظبط.")
    const val notifTitle = "الإشعارات"
    const val notifNote = "عشان يوصلك تنبيه الصلاة وتنبيهاتك المهمة في معادها."
    const val batteryTitle = "توفير البطارية"
    const val batteryOkNote = "بطارية رفيق من غير قيود — تنبيه الصلاة والتنبيهات هتوصل في معادها."
    const val exactTitle = "تنبيه الصلاة في وقته بالظبط"
    const val exactNote = "من غير الإذن ده أندرويد بيأخّر تنبيه الصلاة دقايق، ومفيش طريقة نصلّحها من جوه التطبيق."
    const val exactOkNote = "تنبيه الصلاة بيوصلك في وقته بالظبط."
    const val batteryRestrictedNote = "هيفتحلك إعدادات التطبيق: ادخل على «البطارية» وخلّيها «بدون قيود» عشان تنبيه الصلاة والتنبيهات ما تتأخرش."
    /**
     * The button opens the app's details page. On phones with an autostart gate that page carries the switch too, so
     * the row names it; elsewhere «البطارية» is the whole answer.
     */
    fun batteryNoteFor(manufacturer: String): String =
        if (eg.rafeeq.app.core.BackgroundSettings.hasAutostartGate(manufacturer)) eg.rafeeq.app.profile.NotifDiagnostics.oemGuidanceKey(manufacturer)
        else batteryRestrictedNote
    const val allowLocation = "اسمح بالموقع"
    const val allowNotif = "اسمح بالإشعارات"
    const val openSettings = "افتح الإعدادات"
    const val busy = "جارٍ…"
    const val skip = "تخطّي"
    const val start = "يلا نبدأ"
    const val next = "التالي"
    const val back = "رجوع"
    const val stepOf = "خطوة {n} من 2"

    /** The button a row offers, which depends on whether Android will still show its own dialog. */
    fun actionLabel(kind: RowKind, state: PermState): String = when {
        state == PermState.DENIED -> openSettings
        kind == RowKind.LOCATION -> allowLocation
        else -> allowNotif
    }
}

enum class RowKind { LOCATION, NOTIFICATIONS }

@Composable
private fun PermRow(
    title: String, note: String, granted: Boolean, action: String?, busy: Boolean,
    onAction: () -> Unit, icon: Int
) {
    val p = LocalRafeeq.current
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(40.dp).background(
                if (granted) scheme.primary.copy(alpha = 0.14f) else scheme.onSurface.copy(alpha = 0.08f),
                RoundedCornerShape(RafeeqRadius.control)
            ),
            contentAlignment = Alignment.Center
        ) { Icon(painterResource(icon), null, tint = if (granted) scheme.primary else scheme.onSurface, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(HomeProfileChrome.tr(title), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = scheme.onSurface)
            Text(HomeProfileChrome.tr(note), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText, modifier = Modifier.padding(top = 2.dp))
            if (!granted && action != null) {
                Spacer(Modifier.height(8.dp))
                RfButton(HomeProfileChrome.tr(if (busy) PermsCopy.busy else action), onAction, Modifier.fillMaxWidth(), enabled = !busy)
            }
        }
        if (granted) Icon(
            painterResource(R.drawable.rf_check_circle_2), null, tint = scheme.primary,
            modifier = Modifier.padding(top = 8.dp, start = 8.dp).size(16.dp)
        )
    }
}

/**
 * Shown once, before the app is usable, and reachable later from «حسابي». Legacy's dialog is a card on a scrim; here
 * it is the whole screen, because there is nothing behind it the user should tap yet.
 */
@Composable
fun FirstRunPermissions(
    loc: PermState,
    notif: PermState,
    batteryOk: Boolean?,
    batteryNote: String = PermsCopy.batteryRestrictedNote,
    busyLocation: Boolean = false,
    busyNotif: Boolean = false,
    onAskLocation: () -> Unit = {},
    onAskNotifications: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    exactOk: Boolean? = null,
    onAskExact: () -> Unit = {},
    onClose: () -> Unit = {},
    showWelcome: Boolean = false,
    /** Shown as the third screen of the first-run guide: the bar keeps the guide's three segments, all reached. */
    inGuide: Boolean = false
) {
    val scheme = MaterialTheme.colorScheme
    val p = LocalRafeeq.current
    // Two steps, no scroll (2026-12-16): step 1 location + notifications,
    // step 2 battery + exact alarm. Four rows on one sheet forced a scroll
    // on short phones and buried the start button below the fold.
    var step by remember { mutableStateOf(if (showWelcome) 0 else 1) }
    val hasStep2 = batteryOk != null || exactOk != null
    // The bar counts the permission steps only — the welcome copy itself
    // promises «خطوتين ضبط سريع» (two setup steps), and the dictionary string
    // already in HomeProfileChrome says «خطوة {n} من 2», so no new copy and
    // no i18n edit. On the welcome the segments sit unfilled (the journey
    // ahead, not a step taken); step 1 fills the first, step 2 both. With
    // no second step there is one segment and, as before, no step text.
    // In the guide (30 Dec 2026) the bar is the guide's: three segments, this screen the third, so it does not
    // restart at «خطوة 1 من 2» right after the city and the sections screens filled two of three.
    val totalSteps = if (inGuide) 3 else if (hasStep2) 2 else 1
    val filledSteps = if (inGuide) 3 else step.coerceIn(0, totalSteps)
    val stepText = if (!inGuide && step > 0 && hasStep2) HomeProfileChrome.tr(PermsCopy.stepOf, mapOf("n" to step)) else null
    // No dead thirds (visual 19): the card used to float between two equal
    // weighted spacers at 28-67% of the screen with its two buttons pushed
    // ~60dp apart by SpaceBetween. The identity sits at the top, the card
    // takes the middle and scrolls inside itself on a short phone, and the
    // action row is pinned above the navigation bar with 16dp under it.
    Column(
        Modifier.fillMaxSize().background(scheme.background)
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().widthIn(max = 480.dp).align(Alignment.CenterHorizontally),
            verticalAlignment = Alignment.Top
        ) {
            Image(painterResource(R.drawable.ic_rafeeq_logo), null, Modifier.size(48.dp).clip(RoundedCornerShape(RafeeqRadius.row)))
            Spacer(Modifier.width(12.dp))
            // Top-aligned with 10dp above the bar, so bar and words sit
            // centred against the 48dp logo and nothing moves when the
            // words appear on step 1 (bar 4 + gap 6 + caption ~18 < 48).
            Column(Modifier.weight(1f).padding(top = 10.dp)) {
                // One colour, 4dp: a filled segment per permission step
                // reached, the rest in the hairline role. The words stay
                // for the reader who cannot see the bar; where there are
                // no words (welcome, single step) the bar is decorative
                // and cleared from the semantics tree instead of reading
                // as an unlabelled progress node.
                Row(
                    Modifier.fillMaxWidth().then(
                        stepText?.let { label ->
                            Modifier.semantics(mergeDescendants = true) { contentDescription = label }
                        } ?: Modifier.clearAndSetSemantics {}
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    repeat(totalSteps) { i ->
                        Box(
                            Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(50))
                                .background(if (i < filledSteps) p.brand else p.dividerLine)
                        )
                    }
                }
                if (stepText != null) Text(
                    stepText,
                    fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold,
                    color = p.mutedText, modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        // The card takes the middle of the screen and its content is centred
        // in it, so the free space is split around the words instead of
        // pooling under them; on a short phone or at 130% type the same
        // column scrolls inside the card and the action row stays pinned.
        BoxWithConstraints(
            // fill = false (main, 22 Dec): the card used to take the whole remaining height and centre its text
            // inside it, so on a tall screen the first run showed a big empty card with three lines floating in
            // the middle and ~250dp of nothing above and below. It hugs its content now and the space sits between
            // the card and the pinned action row instead of inside the card.
            Modifier.weight(1f, fill = false).fillMaxWidth().widthIn(max = 480.dp)
                .align(Alignment.CenterHorizontally)
                .background(scheme.surface, RoundedCornerShape(RafeeqRadius.card))
        ) {
            // Kept for the scroll's own use below; the card no longer sizes itself from it.
            @Suppress("UNUSED_VARIABLE") val cardHeight = maxHeight
            // A fresh scroll per step: step 2 must not open where step 1 was left.
            val cardScroll = remember(step) { androidx.compose.foundation.ScrollState(0) }
            Column(Modifier.fillMaxSize().verticalScroll(cardScroll)) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.Center
                ) {
            if (step == 0) {
                Text(HomeProfileChrome.tr(PermsCopy.welcomeTitle), fontSize = eg.rafeeq.app.ui.theme.RafeeqType.heading, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                Text(
                    HomeProfileChrome.tr(PermsCopy.welcomeValue), fontSize = eg.rafeeq.app.ui.theme.RafeeqType.body, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface, modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    HomeProfileChrome.tr(PermsCopy.welcomeNote), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = p.mutedText,
                    modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
                )
            } else {
            Text(HomeProfileChrome.tr(PermsCopy.title), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = scheme.onSurface, textAlign = TextAlign.Start)
            Text(
                HomeProfileChrome.tr(PermsCopy.intro), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            if (step == 1 || !hasStep2) {
                PermRow(
                    PermsCopy.locationTitle, PermsCopy.locationNote, loc == PermState.GRANTED,
                    PermsCopy.actionLabel(RowKind.LOCATION, loc), busyLocation, onAskLocation, R.drawable.rf_transport_map_pin
                )
                PermRow(
                    PermsCopy.notifTitle, PermsCopy.notifNote, notif == PermState.GRANTED,
                    PermsCopy.actionLabel(RowKind.NOTIFICATIONS, notif), busyNotif, onAskNotifications, R.drawable.rf_bell_ring
                )
            } else {
                if (batteryOk != null) {
                    PermRow(
                        PermsCopy.batteryTitle,
                        if (batteryOk) PermsCopy.batteryOkNote else batteryNote,
                        batteryOk, if (batteryOk) null else PermsCopy.openSettings, false, onOpenSettings,
                        R.drawable.rf_battery_charging
                    )
                }
                // Android 14+ does not grant exact alarms by default. Without this row the app simply fired late and
                // nobody could do anything about it from inside the app.
                if (exactOk != null) {
                    PermRow(
                        PermsCopy.exactTitle,
                        if (exactOk) PermsCopy.exactOkNote else PermsCopy.exactNote,
                        exactOk, if (exactOk) null else PermsCopy.openSettings, false, onAskExact,
                        R.drawable.rf_alarm_clock
                    )
                }
            }
            }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().widthIn(max = 480.dp).align(Alignment.CenterHorizontally).padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            if (step == 2 && hasStep2) {
                RfButtonSecondary(HomeProfileChrome.tr(PermsCopy.back), { step = 1 }, Modifier.weight(1f))
            } else {
                RfButtonSecondary(HomeProfileChrome.tr(PermsCopy.skip), onClose, Modifier.weight(1f))
            }
            if (step == 0) RfButton(HomeProfileChrome.tr(PermsCopy.setupPerms), { step = 1 }, Modifier.weight(1f))
            else if (step == 1 && hasStep2) RfButton(HomeProfileChrome.tr(PermsCopy.next), { step = 2 }, Modifier.weight(1f))
            else RfButton(HomeProfileChrome.tr(PermsCopy.start), onClose, Modifier.weight(1f))
        }
    }
}
