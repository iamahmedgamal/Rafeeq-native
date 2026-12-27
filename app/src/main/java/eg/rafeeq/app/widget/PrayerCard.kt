package eg.rafeeq.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.WorshipChrome

internal object PrayerCard {
    // false: hours:minutes in Alexandria, redrawn by the minute alarm. true: live seconds in the system font.
    private const val LIVE_SECONDS = false
    // Held for the product owner's answer: false removes the item and keeps the grid.
    private const val SHOW_CLOCK = true
    private const val SHOW_RAMADAN = true
    private val LABELS = intArrayOf(R.id.widget_strip_label_0, R.id.widget_strip_label_1, R.id.widget_strip_label_2,
        R.id.widget_strip_label_3, R.id.widget_strip_label_4, R.id.widget_strip_label_5)
    private val TIMES = intArrayOf(R.id.widget_strip_time_0, R.id.widget_strip_time_1, R.id.widget_strip_time_2,
        R.id.widget_strip_time_3, R.id.widget_strip_time_4, R.id.widget_strip_time_5)
    private val COLUMNS = intArrayOf(R.id.widget_strip_0, R.id.widget_strip_1, R.id.widget_strip_2,
        R.id.widget_strip_3, R.id.widget_strip_4, R.id.widget_strip_5)

    fun build(context: Context, bounds: WidgetBounds, state: WidgetState, now: Long, place: String,
              clock: CharSequence, ramadan: String, photo: Bitmap?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.rafeeq_widget_prayer_4x2)
        val palette = WidgetPalette.of(context)
        // A dashboard photo is always drawn under the dark scrim, so it takes the dark inks.
        val ink = if (photo != null && !palette.amoled) CardInk("dark", -1, 0xFFD5E8E3.toInt(), 0xFFF4C562.toInt()) else CardInk.of(palette)
        views.setInt(R.id.widget_root, "setLayoutDirection", widgetLayoutDirection())
        if (photo != null && !palette.amoled) {
            views.setImageViewBitmap(R.id.widget_bg, photo)
            views.setInt(R.id.widget_content, "setBackgroundResource", R.drawable.rafeeq_widget_photo_scrim)
        } else {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            views.setImageViewResource(R.id.widget_bg, when (ink.theme) {
                "amoled" -> R.drawable.bg_widget_prayer_amoled
                "light" -> R.drawable.bg_widget_prayer_light
                else -> when (hour) {
                    in 4..6 -> R.drawable.bg_widget_prayer_fajr
                    in 7..16 -> R.drawable.bg_widget_prayer_dark
                    in 17..18 -> R.drawable.bg_widget_prayer_maghrib
                    else -> R.drawable.bg_widget_prayer_night
                }
            })
        }
        val large = context.resources.configuration.fontScale >= 1.5f
        val half = (bounds.widthDp - 32) / 2f
        views.text(context, R.id.widget_place, place, 14f, true, ink.main, half, 22f)
        views.text(context, R.id.widget_clock, if (SHOW_CLOCK) clock.toString() else "", 14f, true, ink.main, half, 22f)

        val ready = state as? WidgetState.Ready
        if (ready == null) {
            views.text(context, R.id.widget_next_label, WorshipChrome.tr("افتح رفيق لتحديث المواقيت"), 14f, false, ink.sub, half, 24f, 2)
            listOf(R.id.widget_date, R.id.widget_countdown, R.id.widget_countdown_tick, R.id.widget_ramadan,
                R.id.widget_sun, R.id.widget_strip_group).forEach { views.setViewVisibility(it, View.GONE) }
            return views
        }
        val label = if (ready.nextIsTomorrow) WorshipChrome.tr("{label} بكرة", mapOf("label" to ready.nextLabel)) else ready.nextLabel
        views.text(context, R.id.widget_next_label, WorshipChrome.tr("باقي على {label}", mapOf("label" to label)), 14f, false, ink.sub, half, 24f)
        // 11sp, and the Gregorian year is dropped (main's call, from Claude's review, 27 Dec 2026): «2026» in a line
        // this small was the least readable thing on the card and the least useful. The line enters 6dp under
        // «باقي على …» so the two do not read as one block.
        val date = listOf(ready.hijri, ready.gregorian.replace(Regex("\\s*\\b\\d{4}\\b\\s*$"), "").trim())
            .filter { it.isNotBlank() }.joinToString(" · ")
        views.setViewPadding(R.id.widget_date, 0, (6 * context.resources.displayMetrics.density).toInt(), 0, 0)
        views.text(context, R.id.widget_date, if (large) "" else date, 11f, false, ink.sub, half + 6, 24f)
        val note = when {
            ready.polar -> WorshipChrome.tr("الشمس مش بتشرق ولا بتغيب النهارده")
            SHOW_RAMADAN && !large -> ramadan
            else -> ""
        }
        // One line, 160dp (Claude, 27 Dec 2026): 100dp wrapped «متبقي 43 يوم على / رمضان» into two lines that
            // landed on top of the countdown digits in a 63.8dp cell (frame wmat-prayer-light-286x249 on
            // 98561d06). WidgetText shrinks a single line instead of wrapping, so 1.3x/1.5x fonts still fit;
            // 22dp of height + 6dp margin keeps «رمضان» above the horizon line at 143dp.
            views.text(context, R.id.widget_ramadan, note, 12f, false, ink.sub, 160f, 22f, 1)

        val remaining = ready.nextAtMillis - now
        // A countdown that cannot be kept exact must not show a stale number (Claude, 27 Dec 2026): with no exact
        // alarm granted the widget can wake late, so it ticks itself instead and the drawn clock is hidden rather
        // than left showing a time that stopped being true.
        val exactAlarm = runCatching { eg.rafeeq.app.core.ExactAlarms.granted(context) }.getOrDefault(false)
        val ticking = LIVE_SECONDS || !exactAlarm
        if (ticking) views.setViewVisibility(R.id.widget_clock, View.GONE)
        if (remaining <= 0L) {
            // The number is gone at zero: «حان وقت العصر» says what is happening instead of a countdown stuck at 0:00.
            views.setViewVisibility(R.id.widget_countdown_tick, View.GONE)
            views.text(context, R.id.widget_countdown,
                WorshipChrome.tr("حان وقت {label}", mapOf("label" to ready.nextLabel)), 16f, true, ink.accent, half, 40f)
        } else if (ticking && remaining > 60_000L) {
            views.setViewVisibility(R.id.widget_countdown, View.GONE)
            views.setViewVisibility(R.id.widget_countdown_tick, View.VISIBLE)
            views.setTextColor(R.id.widget_countdown_tick, ink.accent)
            views.setChronometer(R.id.widget_countdown_tick, SystemClock.elapsedRealtime() + remaining, null, true)
            views.setChronometerCountDown(R.id.widget_countdown_tick, true)
        } else {
            views.setViewVisibility(R.id.widget_countdown_tick, View.GONE)
            views.text(context, R.id.widget_countdown, PrayerCountdown.numericLabel(remaining), 34f, true, ink.accent, half, 40f)
        }

        val density = context.resources.displayMetrics.density
        val fraction = PrayerWidgetLogic.progressFraction(ready.previousAtMillis, ready.nextAtMillis, now).toFloat()
        val side = (16 * density).toInt()
        val travel = (fraction * (bounds.widthDp - 44) * density).toInt()
        val rtl = widgetLayoutDirection() == View.LAYOUT_DIRECTION_RTL
        views.setViewVisibility(R.id.widget_sun, View.VISIBLE)
        // On the light card the sun's #D9A441 ring measured 1.6:1 against the cream (Claude, 27 Dec 2026): the same
        // sun, a darker ring, so it reads without changing what the drawing is.
        views.setImageViewResource(R.id.widget_sun,
            if (ink.theme == "light") R.drawable.widget_sun_light else R.drawable.widget_sun)
        views.setViewPadding(R.id.widget_horizon, if (rtl) side else side + travel, 0, if (rtl) side + travel else side, 0)

        views.setViewVisibility(R.id.widget_strip_group, if (large) View.GONE else View.VISIBLE)
        val column = (bounds.widthDp - 24) / 6f - 4
        for (i in COLUMNS.indices) {
            val row = ready.allRows.getOrNull(i)
            views.setViewVisibility(COLUMNS[i], if (row == null) View.INVISIBLE else View.VISIBLE)
            if (row == null) continue
            views.text(context, LABELS[i], row.label, 12f, false, if (row.isNext) ink.accent else ink.sub, column, 18f)
            views.text(context, TIMES[i], PrayerWidgetLogic.timeParts(row.time).first, 14f, true,
                if (row.isNext) ink.accent else ink.main, column, 20f)
            views.setInt(COLUMNS[i], "setBackgroundResource", if (row.isNext) R.drawable.widget_next_box else 0)
        }
        return views
    }
}
