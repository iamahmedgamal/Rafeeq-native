package eg.rafeeq.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.ui.kit.ArcPoint
import eg.rafeeq.app.ui.kit.DayArc
import eg.rafeeq.app.ui.kit.HorizonPhoto
import eg.rafeeq.app.ui.kit.HorizonScrim
import eg.rafeeq.app.ui.kit.Hz
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.Prayers
import eg.rafeeq.app.worship.WorshipHelpers
import java.time.Instant
import java.time.ZoneId

/** Where the five prayers and the present moment sit along today's arc. Pure, so it is unit-tested. */
object HorizonDay {
    private val HEAD = Regex("^(\\d{1,2}):(\\d{2})")

    private fun minutes(value: String?): Int? = value?.trim()?.let { HEAD.find(it) }?.let { m ->
        m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
    }

    /** The arc's points and the fraction of the day already walked, or null without a full day of times. */
    fun arc(state: WorshipHelpers.DatedState?, nowMs: Long, label: (String) -> String): Pair<List<ArcPoint>, Float>? {
        val day = state?.today ?: return null
        val mins = Prayers.KEYS.map { minutes(day.timings[it]) ?: return null }
        val first = mins.first()
        val last = mins.last()
        if (last <= first) return null
        // Evenly spaced stations, so each name sits under its own dot at any width; the walked part moves
        // between two stations in proportion to the time between those two prayers.
        fun station(i: Int) = (i + 0.5f) / mins.size
        fun at(m: Int): Float {
            if (m <= first) return station(0)
            for (i in 0 until mins.size - 1) if (m < mins[i + 1]) {
                val span = (mins[i + 1] - mins[i]).coerceAtLeast(1)
                return station(i) + (station(i + 1) - station(i)) * (m - mins[i]).toFloat() / span
            }
            return station(mins.size - 1)
        }
        val zone = runCatching { ZoneId.of(state.timezone) }.getOrDefault(PrayerCalendar.EGYPT)
        val local = Instant.ofEpochMilli(nowMs).atZone(zone)
        val nowMin = local.hour * 60 + local.minute
        val isToday = PrayerCalendar.localDateKey(Instant.ofEpochMilli(nowMs), zone) == state.todayKey
        val nextKey = state.next?.key
        val walked = when {
            !isToday -> 0f
            nowMin <= first -> 0.1f * (nowMin.toFloat() / first.coerceAtLeast(1)).coerceIn(0f, 1f)
            nowMin >= last -> (0.9f + 0.1f * ((nowMin - last).toFloat() / (1440 - last).coerceAtLeast(1))).coerceAtMost(1f)
            else -> at(nowMin)
        }
        val points = Prayers.KEYS.mapIndexed { i, key ->
            val passed = isToday && nowMin >= mins[i]
            ArcPoint(label(key), station(i), passed = passed && key != nextKey, next = key == nextKey)
        }
        return points to walked
    }
}

/**
 * The home's one hero in «الأفق»: the dashboard's photograph behind the header, the next prayer in large type with
 * its time, the countdown, and the day's arc. Dark: full-bleed, fading into the page. Light: the same photograph,
 * with its foot rounded off over the paper page, so it stays the one dark object on a light screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HorizonHomeHero(
    state: WorshipHelpers.DatedState?, place: String?, dateLine: String?, noTimesFailed: Boolean,
    onClick: () -> Unit, onRetry: () -> Unit, cacheWarning: String?, header: @Composable () -> Unit,
    clock: () -> Long = { System.currentTimeMillis() },
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val next = state?.next
    val fade = if (dark) Hz.bg else p.night
    val shape = if (dark) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(bottomStart = eg.rafeeq.app.ui.theme.RafeeqRadius.sheet, bottomEnd = eg.rafeeq.app.ui.theme.RafeeqRadius.sheet)
    Box(Modifier.fillMaxWidth().clip(shape).background(p.night)) {
        HorizonPhoto()
        HorizonScrim(into = fade, top = p.night)
        Column(Modifier.fillMaxWidth()) {
            header()
            Column(
                Modifier.fillMaxWidth().clickable(enabled = !noTimesFailed, onClick = onClick)
                    .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 20.dp),
            ) {
                if (next != null) {
                    val nowMs = homeClock(1000L, clock)
                    val target = next.at.toEpochMilli()
                    val nextTime = PrayerCalendar.formatPrayerTime(next.time, key = next.key).let { raw ->
                        if (raw != "—" && next.dateKey != state.todayKey) HomeProfileChrome.tr("بكرة {it}", mapOf("it" to raw)) else raw
                    }
                    val cityName = place?.takeIf { it.isNotBlank() } ?: HomeProfileChrome.tr("القاهرة")
                    Text(HomeProfileChrome.tr("الصلاة الجاية في {place}", mapOf("place" to cityName)),
                        fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                        fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.82f), maxLines = 1)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.Bottom) {
                        Text(HomeProfileChrome.tr(next.label), Modifier.align(Alignment.Bottom), fontSize = 48.sp, lineHeight = RafeeqType.lineHeight(48.sp),
                            fontWeight = FontWeight.Bold, color = Color.White)
                        if (nextTime != "—") Text(nextTime, Modifier.align(Alignment.Bottom).padding(bottom = 10.dp),
                            fontSize = 28.sp, lineHeight = RafeeqType.lineHeight(28.sp),
                            fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.92f))
                    }
                    val words = HomeTime.countdownWords(nowMs, target)
                    val timer = HomeCountdown.words(nowMs, target)
                    Text(HomeProfileChrome.tr("فاضل {time}", mapOf("time" to words)),
                        Modifier.clearAndSetSemantics {
                            contentDescription = HomeProfileChrome.tr("فاضل على صلاة {next_label} {timer}", mapOf("next_label" to next.label, "timer" to timer))
                        },
                        fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        fontWeight = FontWeight.SemiBold, color = p.mint)
                    if (cacheWarning != null) Text(cacheWarning, Modifier.padding(top = 4.dp), fontSize = RafeeqType.caption,
                        lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = Color.White)
                    HorizonDay.arc(state, nowMs) { WorshipChrome.tr(Prayers.arabicOf(it)) }?.let { (points, walked) ->
                        Spacer(Modifier.height(18.dp))
                        DayArc(points, walked, description = HomeProfileChrome.tr("الوقت اللي عدى من الصلاة اللي فاتت لحد صلاة {next_label}", mapOf("next_label" to next.label)))
                    }
                } else {
                    Text(HomeProfileChrome.tr("مواقيت الصلاة"), fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading),
                        fontWeight = FontWeight.Bold, color = Color.White)
                    Text(
                        if (noTimesFailed) HomeProfileChrome.tr("المواقيت مش متاحة دلوقتي. اتأكد من النت وحاول تاني.")
                        else HomeProfileChrome.tr("بنجهّز مواقيت {place}…", mapOf("place" to (place?.takeIf { it.isNotBlank() } ?: HomeProfileChrome.tr("القاهرة")))),
                        color = Color.White, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body))
                    if (noTimesFailed) Box(
                        Modifier.padding(top = 12.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(50))
                            .background(p.mint).clickable(onClick = onRetry)
                            .semantics(mergeDescendants = true) { role = Role.Button }.padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(HomeProfileChrome.tr("حاول تاني"), color = p.night, fontSize = RafeeqType.body,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                if (dateLine != null) Text(dateLine, Modifier.padding(top = 14.dp), fontSize = RafeeqType.label,
                    lineHeight = RafeeqType.lineHeight(RafeeqType.label), fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.72f), maxLines = 2)
            }
        }
    }
}
