package eg.rafeeq.app.dawn

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.ExactAlarms
import eg.rafeeq.app.i18n.DawnChrome
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfAction
import eg.rafeeq.app.ui.kit.RfActionFamily
import eg.rafeeq.app.worship.PrayerDay
import eg.rafeeq.app.worship.ui.WorshipCache

/**
 * The Fajr alarm's one switch, on the prayer screen where the times it depends on are shown.
 *
 * The alarm had no way in before this: the screen that has to be satisfied before the alarm stops was built,
 * compiled and unreachable (main, 28 Dec). This is the switch that arms it.
 *
 * The permissions are asked here, at the moment the person turns it on — never when the screen opens. A permission
 * dialog with no context in front of it is the fastest way to a permanent "no", and a Fajr alarm the phone will not
 * let ring exactly is not something to hide either: when the exact-alarm grant is missing the row says the alarm
 * will be close to Fajr rather than on it, and offers the system screen that fixes it.
 *
 * Turning it off cancels the armed alarm in the same tap, so a switch that reads «متوقف» can never leave yesterday's
 * alarm waiting.
 */
@Composable
fun DawnAlarmCard(store: KeyValueStore, days: List<PrayerDay> = emptyList()) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(DawnScheduler.enabled(ctx)) }
    var exact by remember { mutableStateOf(ExactAlarms.granted(ctx)) }
    // Android 13+ needs POST_NOTIFICATIONS before the full-screen alarm can surface at all.
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val cachedDays = remember(days, on) {
        days.ifEmpty { WorshipCache.calendar(store).ifEmpty { listOfNotNull(WorshipCache.snapshot(store)) } }
    }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MutedText(DawnChrome.tr("منبه الفجر"), size = 13)
        MutedText(DawnChrome.tr("المنبه مايقفش غير لما تصوّر سجادة الصلاة أو الحوض"))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RfAction(
                text = DawnChrome.tr("شغّال"),
                onClick = {
                    if (!on) {
                        on = true
                        DawnScheduler.setEnabled(ctx, true)
                        if (!ExactAlarms.granted(ctx)) ExactAlarms.open(ctx)
                        if (Build.VERSION.SDK_INT >= 33 &&
                            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        DawnScheduler.replan(ctx, cachedDays)
                        exact = ExactAlarms.granted(ctx)
                    }
                },
                modifier = Modifier.weight(1f),
                family = RfActionFamily.Secondary,
                chip = true,
                selected = on,
            )
            RfAction(
                text = DawnChrome.tr("متوقف"),
                onClick = {
                    if (on) {
                        on = false
                        DawnScheduler.setEnabled(ctx, false)
                        DawnScheduler.cancel(ctx)
                    }
                },
                modifier = Modifier.weight(1f),
                family = RfActionFamily.Secondary,
                chip = true,
                selected = !on,
            )
        }
        if (on && !exact) {
            // Never swallowed: the person is told the alarm will be near Fajr, not on it, and given the one screen
            // that grants the exact alarm.
            eg.rafeeq.app.ui.kit.RfAmberNote(
                DawnChrome.tr("المنبه هيرن قريب من الفجر مش في وقته بالظبط. اسمح بالتنبيهات الدقيقة."),
                DawnChrome.tr("اسمح"),
            ) { ExactAlarms.open(ctx) }
        }
    }
}
