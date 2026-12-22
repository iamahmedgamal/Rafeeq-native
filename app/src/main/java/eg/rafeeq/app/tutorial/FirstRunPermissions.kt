package eg.rafeeq.app.tutorial

import eg.rafeeq.app.ui.theme.RafeeqType
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * The copy of the first-run permissions screen, legacy components/FirstRunPermissions.jsx.
 *
 * Legacy's notes promise «تنبيه الأذان» in two places. There is no adhan feature in this build and the notification
 * sound is the phone's own, so both notes say «تنبيه الصلاة» instead. Everything else is legacy's wording, byte for
 * byte, including «تقدر تتخطى دلوقتي وترجع لهم في أي وقت من «حسابي»».
 */
object PermsCopy {
    const val welcomeTitle = "أهلًا بيك في رفيق"
    const val welcomeValue = "صلاتك وخدماتك ومواصلاتك في مكان واحد."
    const val welcomeNote = "خطوتين ظبط سريع عشان المواقيت والتنبيهات تشتغل صح. ولو تخطيت دلوقتي، هنطلب كل إذن تاني بس لما تحتاجه فعلًا."
    const val setupPerms = "ظبط الأذونات"
    const val title = "أذونات رفيق"
    const val intro = "شوية ظبط سريع عشان الخدمات المهمة تشتغل صح. تقدر تتخطى دلوقتي وترجع لهم في أي وقت من «حسابي»."
    const val locationTitle = "الموقع (GPS)"
    val locationNote = HomeProfileChrome.tr("عشان مواقيت الصلاة والطقس تتظبط على مكانك بالظبط.")
    const val notifTitle = "الإشعارات"
    const val notifNote = "عشان يوصلك تنبيه الصلاة وتنبيهاتك المهمة في معادها."
    const val batteryTitle = "توفير البطارية"
    const val batteryOkNote = "بطارية رفيق من غير قيود — تنبيه الصلاة والتنبيهات هتوصل في معادها."
    const val exactTitle = "تنبيه الصلاة في وقته بالظبط"
    const val exactNote = "من غير الإذن ده أندرويد بيأخّر تنبيه الصلاة دقايق، ومفيش طريقة نصلّحها من جوه التطبيق."
    const val exactOkNote = "تنبيه الصلاة بيوصلك في وقته بالظبط."
    const val batteryRestrictedNote = "هيفتحلك إعدادات التطبيق: ادخل على «البطارية» وخلّيها «بدون قيود» عشان تنبيه الصلاة والتنبيهات ما تتأخرش."
    const val allowLocation = "اسمح بالموقع"
    const val allowNotif = "اسمح بالإشعارات"
    const val openSettings = "افتح الإعدادات"
    const val busy = "جاري…"
    const val skip = "تخطى دلوقتي"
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
            painterResource(R.drawable.lucide_check_circle_2), null, tint = scheme.primary,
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
    busyLocation: Boolean = false,
    busyNotif: Boolean = false,
    onAskLocation: () -> Unit = {},
    onAskNotifications: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    exactOk: Boolean? = null,
    onAskExact: () -> Unit = {},
    onClose: () -> Unit = {},
    showWelcome: Boolean = false
) {
    val scheme = MaterialTheme.colorScheme
    // Two steps, no scroll (2026-12-16): step 1 location + notifications,
    // step 2 battery + exact alarm. Four rows on one sheet forced a scroll
    // on short phones and buried the start button below the fold.
    var step by remember { mutableStateOf(if (showWelcome) 0 else 1) }
    val hasStep2 = batteryOk != null || exactOk != null
    Column(
        Modifier.fillMaxSize().background(scheme.background).padding(horizontal = 20.dp, vertical = 24.dp)
    ) {
        // Equal spacers, and the card centred horizontally with a width cap
        // (Muse, 2026-12-19, item 4: «فراغ ميت وغير سيمتري»). The old pair was
        // 1f above and 1.2f below, so the sheet sat off-centre by a fifth of
        // the free space on every phone, and on a tablet the card stretched
        // edge to edge under a 20dp inset.
        Spacer(Modifier.weight(1f))
        Column(
            Modifier.fillMaxWidth().widthIn(max = 480.dp).align(Alignment.CenterHorizontally)
                .background(scheme.surface, RoundedCornerShape(RafeeqRadius.card)).padding(16.dp)
        ) {
            if (step == 0) {
                Image(painterResource(R.drawable.ic_rafeeq_logo), null, Modifier.size(64.dp).clip(RoundedCornerShape(RafeeqRadius.row)))
                Spacer(Modifier.height(16.dp))
                Text(HomeProfileChrome.tr(PermsCopy.welcomeTitle), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                Text(
                    HomeProfileChrome.tr(PermsCopy.welcomeValue), fontSize = 15.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface, modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    HomeProfileChrome.tr(PermsCopy.welcomeNote), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText,
                    modifier = Modifier.padding(top = 6.dp, bottom = 8.dp)
                )
            } else {
            Text(HomeProfileChrome.tr(PermsCopy.title), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = scheme.onSurface, textAlign = TextAlign.Start)
            Text(
                HomeProfileChrome.tr(PermsCopy.intro), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            if (hasStep2) {
                Text(
                    HomeProfileChrome.tr(PermsCopy.stepOf, mapOf("n" to step)), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold,
                    color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText
                )
            }
            if (step == 1 || !hasStep2) {
                PermRow(
                    PermsCopy.locationTitle, PermsCopy.locationNote, loc == PermState.GRANTED,
                    PermsCopy.actionLabel(RowKind.LOCATION, loc), busyLocation, onAskLocation, R.drawable.lucide_map_pin
                )
                PermRow(
                    PermsCopy.notifTitle, PermsCopy.notifNote, notif == PermState.GRANTED,
                    PermsCopy.actionLabel(RowKind.NOTIFICATIONS, notif), busyNotif, onAskNotifications, R.drawable.lucide_bell_ring
                )
            } else {
                if (batteryOk != null) {
                    PermRow(
                        PermsCopy.batteryTitle,
                        if (batteryOk) PermsCopy.batteryOkNote else PermsCopy.batteryRestrictedNote,
                        batteryOk, if (batteryOk) null else PermsCopy.openSettings, false, onOpenSettings,
                        R.drawable.lucide_battery_charging
                    )
                }
                // Android 14+ does not grant exact alarms by default. Without this row the app simply fired late and
                // nobody could do anything about it from inside the app.
                if (exactOk != null) {
                    PermRow(
                        PermsCopy.exactTitle,
                        if (exactOk) PermsCopy.exactOkNote else PermsCopy.exactNote,
                        exactOk, if (exactOk) null else PermsCopy.openSettings, false, onAskExact,
                        R.drawable.lucide_alarm_clock
                    )
                }
            }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (step == 0) {
                    RfButtonSecondary(HomeProfileChrome.tr(PermsCopy.skip), onClose)
                } else if (step == 2 && hasStep2) {
                    RfButtonSecondary(HomeProfileChrome.tr(PermsCopy.back), { step = 1 })
                } else {
                    RfButtonSecondary(HomeProfileChrome.tr(PermsCopy.skip), onClose)
                }
                if (step == 0) RfButton(HomeProfileChrome.tr(PermsCopy.setupPerms), { step = 1 })
                else if (step == 1 && hasStep2) RfButton(HomeProfileChrome.tr(PermsCopy.next), { step = 2 })
                else RfButton(HomeProfileChrome.tr(PermsCopy.start), onClose)
            }
        }
        Spacer(Modifier.weight(1f))
    }
}
