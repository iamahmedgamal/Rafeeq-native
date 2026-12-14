package eg.rafeeq.app.tutorial

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import eg.rafeeq.app.R
import eg.rafeeq.app.core.PermState
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.mutedText

/**
 * The copy of the first-run permissions screen, legacy components/FirstRunPermissions.jsx.
 *
 * Legacy's notes promise «تنبيه الأذان» in two places. There is no adhan feature in this build and the notification
 * sound is the phone's own, so both notes say «تنبيه الصلاة» instead. Everything else is legacy's wording, byte for
 * byte, including «تقدر تتخطى دلوقتي وترجع لهم في أي وقت من «حسابي»».
 */
object PermsCopy {
    const val title = "أذونات رفيق"
    const val intro = "شوية ظبط سريع عشان الخدمات المهمة تشتغل صح. تقدر تتخطى دلوقتي وترجع لهم في أي وقت من «حسابي»."
    const val locationTitle = "الموقع (GPS)"
    const val locationNote = "عشان مواقيت الصلاة والطقس تتظبط على مكانك بالظبط."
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
                RoundedCornerShape(12.dp)
            ),
            contentAlignment = Alignment.Center
        ) { Icon(painterResource(icon), null, tint = if (granted) scheme.primary else scheme.onSurface, modifier = Modifier.size(19.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface)
            Text(note, fontSize = 12.sp, lineHeight = 20.sp, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText, modifier = Modifier.padding(top = 2.dp))
            if (!granted && action != null) {
                Spacer(Modifier.height(8.dp))
                RfButton(if (busy) PermsCopy.busy else action, onAction, Modifier.fillMaxWidth(), enabled = !busy)
            }
        }
        if (granted) Icon(
            painterResource(R.drawable.lucide_check_circle_2), null, tint = scheme.primary,
            modifier = Modifier.padding(top = 8.dp, start = 8.dp).size(18.dp)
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
    onClose: () -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        // legacy scrolls inside the card (max-h-[85vh] overflow-y-auto); three rows and two buttons do not fit a
        // short phone, so the whole sheet scrolls rather than clipping the battery row
        // Item 2 (2026-12-09): the first-run disclaimer reads smaller and takes less of the screen — tighter
        // padding and a smaller title, mirroring the web's shrink (p-6 -> p-5, text-2xl -> text-xl).
        Modifier.fillMaxSize().background(scheme.background).verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().background(scheme.surface, RoundedCornerShape(20.dp)).padding(16.dp)
        ) {
            Text(PermsCopy.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface, textAlign = TextAlign.Start)
            Text(
                PermsCopy.intro, fontSize = 12.sp, lineHeight = 20.sp, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            PermRow(
                PermsCopy.locationTitle, PermsCopy.locationNote, loc == PermState.GRANTED,
                PermsCopy.actionLabel(RowKind.LOCATION, loc), busyLocation, onAskLocation, R.drawable.lucide_map_pin
            )
            PermRow(
                PermsCopy.notifTitle, PermsCopy.notifNote, notif == PermState.GRANTED,
                PermsCopy.actionLabel(RowKind.NOTIFICATIONS, notif), busyNotif, onAskNotifications, R.drawable.lucide_bell_ring
            )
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
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(PermsCopy.skip, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = eg.rafeeq.app.ui.theme.LocalRafeeq.current.mutedText, modifier = Modifier.clickableNoRipple(onClose).padding(horizontal = 8.dp, vertical = 10.dp))
                RfButton(PermsCopy.start, onClose)
            }
        }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)
