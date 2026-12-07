package eg.rafeeq.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import eg.rafeeq.app.R
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * The home-screen prayer widget. It draws the snapshot the app writes and computes nothing about
 * where the person is: no city, no zone and no time is ever filled in here. When the snapshot has no
 * place or no usable day, it says so and shows no number.
 */
class PrayerWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) render(context, manager, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> refreshAll(context)
        }
    }

    companion object {
        const val PREFS = "rafeeq_widget"
        const val KEY_SNAPSHOT = "snapshot"
        const val ACTION_REFRESH = "eg.rafeeq.app.widget.REFRESH"
        private const val REQUEST_REFRESH = 9911
        private const val STALE_RECHECK_MILLIS = 15L * 60L * 1000L

        private val MERIDIEM_COLOR = 0xFF7FE3C4.toInt()
        private const val THIN_SPACE = "\u2009"

        /**
         * The row's time with its meridiem set apart: bold, in the card's accent colour, a touch larger
         * and behind a thin space, while the digits keep the row's own size and colour. At 12sp «ص» and
         * «م» are the same smudge, and the letter is the whole difference between five in the morning and
         * five in the evening. No view is added, so a launcher that drops the spans still draws a correct
         * row rather than a broken one.
         */
        private fun rowText(label: String, time: String): CharSequence {
            val parts = PrayerWidgetLogic.timeParts(time)
            if (parts.second.isEmpty()) return "$label · \u200E${parts.first}"
            val text = SpannableString("$label · \u200E${parts.first}$THIN_SPACE${parts.second}")
            val start = text.length - parts.second.length
            text.setSpan(RelativeSizeSpan(1.15f), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(StyleSpan(Typeface.BOLD), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(ForegroundColorSpan(MERIDIEM_COLOR), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return text
        }

        private val ROW_IDS = intArrayOf(
            R.id.widget_row_0, R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3, R.id.widget_row_4
        )

        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, PrayerWidgetProvider::class.java))
            if (ids == null) return
            for (id in ids) render(context, manager, id)
        }

        /** Parses the stored snapshot. Anything unreadable is treated as no snapshot, never as a default. */
        fun parse(raw: String?): WidgetSnapshot {
            if (raw.isNullOrEmpty()) return WidgetSnapshot()
            val json = try {
                JSONObject(raw)
            } catch (error: Exception) {
                return WidgetSnapshot()
            }
            if (json.optInt("version", 0) != 1) return WidgetSnapshot()
            val dhikr = ArrayList<String>()
            val dhikrArray = json.optJSONArray("dhikr")
            if (dhikrArray != null) {
                for (index in 0 until dhikrArray.length()) {
                    val text = dhikrArray.optString(index, "").trim()
                    if (text.isNotEmpty()) dhikr.add(text)
                }
            }
            val days = ArrayList<WidgetDay>()
            val dayArray = json.optJSONArray("days")
            if (dayArray != null) {
                for (index in 0 until dayArray.length()) {
                    val day = dayArray.optJSONObject(index) ?: continue
                    val dateKey = day.optString("dateKey", "")
                    if (dateKey.length != 10) continue
                    days.add(
                        WidgetDay(
                            dateKey = dateKey,
                            hijri = day.optString("hijri", ""),
                            fajr = day.optString(KEY_FAJR, ""),
                            sunrise = day.optString(KEY_SUNRISE, ""),
                            dhuhr = day.optString(KEY_DHUHR, ""),
                            asr = day.optString(KEY_ASR, ""),
                            maghrib = day.optString(KEY_MAGHRIB, ""),
                            isha = day.optString(KEY_ISHA, "")
                        )
                    )
                }
            }
            return WidgetSnapshot(
                place = json.optString("place", ""),
                method = json.optString("method", ""),
                timezone = json.optString("timezone", ""),
                dhikr = dhikr,
                days = days
            )
        }

        private fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val snapshot = parse(prefs.getString(KEY_SNAPSHOT, null))
            val now = System.currentTimeMillis()
            val state = PrayerWidgetLogic.state(snapshot, now)

            val options = manager.getAppWidgetOptions(widgetId)
            val minWidth = if (options != null) options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) else 0
            val large = minWidth >= 250
            val layoutId = if (large) R.layout.rafeeq_widget_prayer_large else R.layout.rafeeq_widget_prayer_compact
            val views = RemoteViews(context.packageName, layoutId)

            when (state) {
                WidgetState.NoPlace -> {
                    views.setTextViewText(R.id.widget_place, "رفيق · مواقيت الصلاة")
                    views.setTextViewText(R.id.widget_next_label, "افتح رفيق عشان نعرف مكانك")
                    views.setViewVisibility(R.id.widget_next_time, View.GONE)
                    views.setViewVisibility(R.id.widget_countdown, View.GONE)
                    views.setViewVisibility(R.id.widget_note, View.GONE)
                    if (large) {
                        views.setViewVisibility(R.id.widget_hijri, View.GONE)
                        views.setViewVisibility(R.id.widget_dhikr, View.GONE)
                        for (rowId in ROW_IDS) views.setViewVisibility(rowId, View.GONE)
                    }
                }
                is WidgetState.NoTimes -> {
                    views.setTextViewText(R.id.widget_place, state.place)
                    views.setTextViewText(R.id.widget_next_label, "افتح رفيق لتحديث المواقيت")
                    views.setViewVisibility(R.id.widget_next_time, View.GONE)
                    views.setViewVisibility(R.id.widget_countdown, View.GONE)
                    views.setViewVisibility(R.id.widget_note, View.GONE)
                    if (large) {
                        views.setViewVisibility(R.id.widget_hijri, View.GONE)
                        views.setViewVisibility(R.id.widget_dhikr, View.GONE)
                        for (rowId in ROW_IDS) views.setViewVisibility(rowId, View.GONE)
                    }
                }
                is WidgetState.Ready -> {
                    views.setTextViewText(R.id.widget_place, state.place)
                    views.setTextViewText(R.id.widget_next_label, state.nextLabel)
                    views.setViewVisibility(R.id.widget_next_time, View.VISIBLE)
                    views.setTextViewText(R.id.widget_next_time, state.nextTime)
                    views.setViewVisibility(R.id.widget_countdown, View.VISIBLE)
                    if (Build.VERSION.SDK_INT >= 24) {
                        views.setChronometerCountDown(R.id.widget_countdown, true)
                        views.setChronometer(
                            R.id.widget_countdown,
                            SystemClock.elapsedRealtime() + (state.nextAtMillis - now).coerceAtLeast(0L),
                            "بعد %s",
                            true
                        )
                    } else {
                        views.setChronometer(
                            R.id.widget_countdown,
                            SystemClock.elapsedRealtime(),
                            PrayerWidgetLogic.countdownLabel(state.nextAtMillis - now),
                            false
                        )
                    }
                    if (state.polar) {
                        views.setViewVisibility(R.id.widget_note, View.VISIBLE)
                        views.setTextViewText(R.id.widget_note, "الشمس مش بتشرق ولا بتغيب النهاردة")
                    } else {
                        views.setViewVisibility(R.id.widget_note, View.GONE)
                    }
                    if (large) {
                        if (state.hijri.isEmpty()) {
                            views.setViewVisibility(R.id.widget_hijri, View.GONE)
                        } else {
                            views.setViewVisibility(R.id.widget_hijri, View.VISIBLE)
                            views.setTextViewText(R.id.widget_hijri, state.hijri)
                        }
                        for (index in ROW_IDS.indices) {
                            val row = state.rows.getOrNull(index)
                            if (row == null) {
                                views.setViewVisibility(ROW_IDS[index], View.GONE)
                            } else {
                                views.setViewVisibility(ROW_IDS[index], View.VISIBLE)
                                views.setTextViewText(ROW_IDS[index], rowText(row.label, row.time))
                            }
                        }
                        if (state.dhikr.isEmpty()) {
                            views.setViewVisibility(R.id.widget_dhikr, View.GONE)
                        } else {
                            views.setViewVisibility(R.id.widget_dhikr, View.VISIBLE)
                            views.setTextViewText(R.id.widget_dhikr, state.dhikr)
                        }
                    }
                }
            }

            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            if (launch != null) {
                val tap = PendingIntent.getActivity(
                    context, REQUEST_REFRESH, launch,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, tap)
            }
            manager.updateAppWidget(widgetId, views)
            scheduleNext(context, snapshot, state, now)
        }

        /**
         * One alarm, at the next prayer or the next local midnight in the place's own zone, whichever is
         * first. The countdown itself is drawn by the system clock, so a late alarm never shows a wrong
         * number.
         */
        private fun scheduleNext(context: Context, snapshot: WidgetSnapshot, state: WidgetState, now: Long) {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, PrayerWidgetProvider::class.java).setAction(ACTION_REFRESH)
            val pending = PendingIntent.getBroadcast(
                context, REQUEST_REFRESH, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val zoneId = snapshot.timezone.trim()
            val zone = if (zoneId.isEmpty()) TimeZone.getDefault() else TimeZone.getTimeZone(zoneId)
            val midnight = nextMidnight(zone, now)
            val at = when (state) {
                is WidgetState.Ready -> minOf(state.nextAtMillis + 1_000L, midnight)
                else -> minOf(now + STALE_RECHECK_MILLIS, midnight)
            }
            try {
                if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms()) {
                    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                } else {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
                }
            } catch (error: SecurityException) {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        }

        private fun nextMidnight(zone: TimeZone, now: Long): Long {
            val calendar = Calendar.getInstance(zone, Locale.US)
            calendar.timeInMillis = now
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 2)
            calendar.set(Calendar.MILLISECOND, 0)
            calendar.add(Calendar.DAY_OF_MONTH, 1)
            return calendar.timeInMillis
        }
    }
}
