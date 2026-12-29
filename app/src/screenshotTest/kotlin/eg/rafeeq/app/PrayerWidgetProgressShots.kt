package eg.rafeeq.app

import android.view.View
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.widget.PrayerCard
import eg.rafeeq.app.widget.WidgetBounds
import eg.rafeeq.app.widget.WidgetRow
import eg.rafeeq.app.widget.WidgetState
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit

/**
 * The prayer card's progress bar at the three states that decide whether it reads as a bar at all (main,
 * 29 Dec 2026): just started (0 per cent), a little past the start (5 per cent) and nearly done (95 per cent).
 *
 * Why a shot test and not an assertion: the card is drawn through RemoteViews, so nothing but pixels can say
 * whether a 5 per cent fill looks like 5 per cent. The arithmetic that positions the fill is held to values in
 * `WidgetProgressBarTest`; these three frames are the other half.
 *
 * Framed at the real placed size of the 4x2 widget, 288.7 x 190.5dp, at 3x: 867 x 572 pixels. Not a harness size.
 */
class PrayerWidgetProgressShots {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 867, screenHeight = 572, density = Density.XHIGH)
    )

    private val density = 3f

    /** Isha 18:34 to Fajr 05:01 - the night the bar was asked for - sampled at [fraction]. */
    private fun readyAt(fraction: Float): Pair<WidgetState.Ready, Long> {
        val isha = 1_800_000_000_000L
        val fajr = isha + TimeUnit.HOURS.toMillis(10) + TimeUnit.MINUTES.toMillis(27)
        val now = isha + ((fajr - isha) * fraction).toLong()
        val rows = listOf(
            WidgetRow("fajr", "الفجر", "05:01", false),
            WidgetRow("dhuhr", "الظهر", "11:45", false),
            WidgetRow("asr", "العصر", "14:45", false),
            WidgetRow("maghrib", "المغرب", "17:05", false),
            WidgetRow("isha", "العشاء", "18:34", false)
        )
        val ready = WidgetState.Ready(
            place = "القاهرة",
            method = "الهيئة المصرية العامة للمساحة",
            hijri = "٢٠ رجب ١٤٤٨",
            polar = false,
            rows = rows,
            nextLabel = "الفجر",
            nextTime = "05:01",
            nextAtMillis = fajr,
            dhikr = "",
            previousAtMillis = isha,
            gregorian = "9 يناير",
            nextIsTomorrow = true,
            allRows = listOf(
                WidgetRow("fajr", "الفجر", "05:01", true),
                WidgetRow("sunrise", "الشروق", "06:38", false),
                WidgetRow("dhuhr", "الظهر", "11:45", false),
                WidgetRow("asr", "العصر", "14:45", false),
                WidgetRow("maghrib", "المغرب", "17:05", false),
                WidgetRow("isha", "العشاء", "18:34", false)
            ),
            friday = false
        )
        return ready to now
    }

    private fun shot(name: String, fraction: Float) {
        val (ready, now) = readyAt(fraction)
        val views = PrayerCard.build(
            paparazzi.context, WidgetBounds(289, 191), ready, now, "القاهرة", "10:26", "", null
        )
        val view = views.apply(paparazzi.context, null)
        val w = (289 * density).toInt()
        val h = (191 * density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, w, h)
        paparazzi.snapshot(view, name)
    }

    @Test
    fun prayerBarJustStarted() = shot("prayer_bar_0", 0f)

    @Test
    fun prayerBarFivePercent() = shot("prayer_bar_5", 0.05f)

    @Test
    fun prayerBarNinetyFivePercent() = shot("prayer_bar_95", 0.95f)
}
