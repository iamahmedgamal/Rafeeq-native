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
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        if (photo != null && !palette.amoled) {
            views.setImageViewBitmap(R.id.widget_bg, photo)
            views.setInt(R.id.widget_content, "setBackgroundResource", R.drawable.rafeeq_widget_photo_scrim)
        } else {
            val bgRes = when (ink.theme) {
                "amoled" -> R.drawable.bg_widget_prayer_amoled
                "light" -> R.drawable.bg_widget_prayer_light
                else -> when (hour) {
                    in 4..6 -> R.drawable.bg_widget_prayer_fajr
                    in 7..16 -> R.drawable.bg_widget_prayer_dark
                    in 17..18 -> R.drawable.bg_widget_prayer_maghrib
                    else -> R.drawable.bg_widget_prayer_night
                }
            }
            // The mosque is drawn into the card's own bitmap at a share of the measured height (main, 27 Dec
            // 2026). As a separate view with a fixed bottom margin it was tuned on the harness's 354x193 card;
            // the launcher draws 288x197, the strip's top sits at 58.7dp there instead of 54, and the minarets
            // ran 4.7dp into «العشاء». The strip's top is (12+36+2)/168 of the height by the layout's own
            // weights, so drawing at that share cannot drift on any card size.
            val mosqueRes = when (ink.theme) {
                "amoled" -> R.drawable.widget_mosque_amoled
                "light" -> R.drawable.widget_mosque_light
                else -> when (hour) {
                    in 4..6 -> R.drawable.widget_mosque_fajr
                    in 7..16 -> R.drawable.widget_mosque_dark
                    in 17..18 -> R.drawable.widget_mosque_maghrib
                    else -> R.drawable.widget_mosque_night
                }
            }
            val density = context.resources.displayMetrics.density
            val wPx = (bounds.widthDp * density).toInt().coerceAtLeast(1)
            val hPx = (bounds.heightDp * density).toInt().coerceAtLeast(1)
            val card = android.graphics.Bitmap.createBitmap(wPx, hPx, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(card)
            androidx.core.content.ContextCompat.getDrawable(context, bgRes)?.let {
                it.setBounds(0, 0, wPx, hPx); it.draw(canvas)
            }
            if (bounds.heightDp >= 160) {
                androidx.core.content.ContextCompat.getDrawable(context, mosqueRes)?.let {
                    val mh = (42 * density).toInt()
                    val stripTop = (hPx * (50f / 168f)).toInt()
                    val bottom = hPx - stripTop
                    it.setBounds(0, bottom - mh, (82 * density).toInt(), bottom)
                    it.draw(canvas)
                }
            }
            views.setImageViewBitmap(R.id.widget_bg, card)
        }
        // The mosque is a fixed drawing now, not a share of the card (main, 27 Dec 2026): 42dp at the bottom,
        // behind the content, so no card height can push its minarets into the date line. Below 160dp a 42dp
        // drawing plus the six-time strip has no room, so it goes rather than crowding the text - the threshold
        // is where the minaret tips would meet the date line, not a taste call. A chosen photo keeps its own
        // frame and draws no mosque, as before.
        // The mosque is part of the background bitmap now, so its own view stays hidden.
        views.setViewVisibility(R.id.widget_mosque, View.GONE)
        val large = context.resources.configuration.fontScale >= 1.5f
        val half = (bounds.widthDp - 32) / 2f
        views.text(context, R.id.widget_place, place, 14f, true, ink.main, half, 22f)
        // The mark belongs in the header (main, 28 Dec 2026): the card carried the city and the clock but nothing
        // that said whose card it is. The drawable was in the tree already (ic_rafeeq_logo_widget_light) and no
        // layout used it. Light gets the pale tile, the dark themes the dark one.
        views.setImageViewResource(R.id.widget_logo,
            if (ink.theme == "light") R.drawable.ic_rafeeq_logo_widget_light else R.drawable.ic_rafeeq_logo)
        views.text(context, R.id.widget_clock, if (SHOW_CLOCK) clock.toString() else "", 14f, true, ink.main, half, 22f)

        val ready = state as? WidgetState.Ready
        if (ready == null) {
            views.text(context, R.id.widget_next_label, WorshipChrome.tr("افتح رفيق لتحديث المواقيت"), 14f, false, ink.sub, half, 24f, 2)
            listOf(R.id.widget_date, R.id.widget_countdown, R.id.widget_countdown_tick, R.id.widget_ramadan,
                R.id.widget_progress_box, R.id.widget_strip_group).forEach { views.setViewVisibility(it, View.GONE) }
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
            // A short card gives the note a 16dp box (main, 27 Dec 2026): at 22dp its bitmap pushed past its own row
            // and the horizon bar drew through the last 1.3dp of the glyphs.
            views.text(context, R.id.widget_ramadan, note, 12f, false, ink.sub, 160f, if (bounds.heightDp < 210) 16f else 22f, 1)

        // The countdown's bitmap cannot be taller than the row it sits in (main, 27 Dec 2026): it had a fixed
        // 40dp cap while the row is 48/168 of the card, so at a phone's ~190dp the row is 54dp and the digits'
        // 40dp plus the Ramadan line's 22dp do not fit - the two met in one ink band at 166dp (76.3..110.0 on
        // wmat-prayer-light-191x166). The cap follows the row: never above 40dp, never below 18.
        val countdownCap = (bounds.heightDp * 48f / 168f - 22f - 4f).coerceIn(18f, 40f)
        val remaining = ready.nextAtMillis - now
        // A countdown that cannot be kept exact must not show a stale number (Claude, 27 Dec 2026): with no exact
        // alarm granted the widget can wake late, so it ticks itself instead and the drawn clock is hidden rather
        // than left showing a time that stopped being true.
        val exactAlarm = runCatching { eg.rafeeq.app.core.ExactAlarms.granted(context) }.getOrDefault(false)
        val ticking = LIVE_SECONDS || !exactAlarm
        // The clock stays on the card (main, 28 Dec 2026): hiding it whenever the exact alarm was missing meant a
        // shipped widget with no clock at all on any device that had not granted it - Ahmed asked for the clock, and
        // its absence is a defect, not a preference. The countdown keeps the chronometer when it cannot be kept
        // exact; the clock is the Alexandria time the last update drew, and the same update redraws it.
        if (remaining <= 0L) {
            // The number is gone at zero: «حان وقت العصر» says what is happening instead of a countdown stuck at 0:00.
            views.setViewVisibility(R.id.widget_countdown_tick, View.GONE)
            views.text(context, R.id.widget_countdown,
                WorshipChrome.tr("حان وقت {label}", mapOf("label" to ready.nextLabel)), 16f, true, ink.accent, half, countdownCap)
        } else if (ticking && remaining > 60_000L) {
            views.setViewVisibility(R.id.widget_countdown, View.GONE)
            views.setViewVisibility(R.id.widget_countdown_tick, View.VISIBLE)
            views.setTextColor(R.id.widget_countdown_tick, ink.accent)
            views.setChronometer(R.id.widget_countdown_tick, SystemClock.elapsedRealtime() + remaining, null, true)
            views.setChronometerCountDown(R.id.widget_countdown_tick, true)
        } else {
            views.setViewVisibility(R.id.widget_countdown_tick, View.GONE)
            views.text(context, R.id.widget_countdown, PrayerCountdown.numericLabel(remaining), 34f, true, ink.accent, half, countdownCap)
        }

        val density = context.resources.displayMetrics.density
        val fraction = PrayerWidgetLogic.progressFraction(ready.previousAtMillis, ready.nextAtMillis, now).toFloat()
        val side = (16 * density).toInt()
        val rtl = widgetLayoutDirection() == View.LAYOUT_DIRECTION_RTL
        // The bar stops short of the mosque (main, 28 Dec 2026): it ran the full width and crossed the silhouette's
        // base, which is what made the drawing read as clip art with a rule through it. The mosque is drawn into the
        // background at 28 per cent of the card's width from the END edge, so the track keeps clear of that share.
        val mosqueInset = (bounds.widthDp * 0.28f * density).toInt()
        views.setViewPadding(R.id.widget_horizon, side, 0, side + mosqueInset, 0)
        // A real bar (main, 29 Dec 2026): the track spans the width and the fill starts at the start edge and stops
        // at the elapsed share, so the bar's length IS the progress. It used to be a 2dp line whose visible width was
        // the share REMAINING, with a sun riding that edge - at a phone's card it read as a horizon under the mosque
        // and 5 per cent looked like 100. The fill's box is padded on the end side by what is left, and the sun is
        // gone: it was 14dp tall in a 13.6dp row.
        val trackPx = ((bounds.widthDp - 32) * density).toInt() - mosqueInset
        val travel = PrayerWidgetLogic.progressTravelPx(fraction, trackPx)
        views.setViewPadding(R.id.widget_progress_box,
            if (rtl) travel else 0, 0, if (rtl) 0 else travel, 0)
        // Two weights, one hue: the track is the accent at a fifth of its alpha and 2dp, the fill is the accent at
        // full strength and 6dp. Both from the palette, so a theme change moves them together.
        // The marker that makes a small share legible (main, 29 Dec 2026): at 5 per cent the fill is 8dp of colour,
        // which without a mark on its edge reads as a rendering slip. Same ink as the sun the old horizon line
        // carried, chosen for the card's theme as before.
        views.setViewVisibility(R.id.widget_sun, View.VISIBLE)
        views.setImageViewResource(R.id.widget_sun,
            if (ink.theme == "light") R.drawable.widget_progress_dot_light else R.drawable.widget_progress_dot)
        val accent = palette.color(R.color.widget_accent)
        views.setInt(R.id.widget_horizon_line, "setBackgroundColor", (accent and 0x00FFFFFF) or (0x33 shl 24))
        views.setInt(R.id.widget_progress_fill, "setBackgroundColor", accent or (0xFF shl 24))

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
