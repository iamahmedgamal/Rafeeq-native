package eg.rafeeq.app.widget

import android.content.Context
import eg.rafeeq.app.worship.PrayerDay
import org.json.JSONArray
import org.json.JSONObject

/**
 * The widget's only door in from the app: build the snapshot the provider parses, store it, redraw.
 *
 * There is no network in the widget and no second prayer-time source: the app already holds the days it
 * fetched from AlAdhan, so it hands them over here and the widget only draws. Until the app calls this
 * once, the widget shows its own empty state - «افتح رفيق عشان نعرف مكانك» - and never a guessed time.
 */
object PrayerWidgetPush {
    const val VERSION = 1

    /** AlAdhan's key in the app's map to the widget's own key. */
    private val TIMING_KEYS = listOf(
        "Fajr" to KEY_FAJR,
        "Sunrise" to KEY_SUNRISE,
        "Dhuhr" to KEY_DHUHR,
        "Asr" to KEY_ASR,
        "Maghrib" to KEY_MAGHRIB,
        "Isha" to KEY_ISHA
    )

    private val DATE_KEY = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /**
     * The snapshot JSON: version, the place and its own zone, the dhikr list, and one row per day with the
     * six times flat under the widget's own keys. Days without a real date key are dropped, never defaulted.
     */
    fun snapshot(days: List<PrayerDay>, place: String, method: String, dhikr: List<String>): String {
        val json = JSONObject()
        json.put("version", VERSION)
        json.put("place", place)
        json.put("method", method)
        json.put("timezone", days.firstOrNull { !it.timezone.isNullOrBlank() }?.timezone.orEmpty())
        json.put("dhikr", JSONArray(dhikr.filter { it.isNotBlank() }))
        val array = JSONArray()
        for (day in days) {
            if (!DATE_KEY.matches(day.dateKey)) continue
            val row = JSONObject()
            row.put("dateKey", day.dateKey)
            row.put("hijri", day.hijri)
            for ((from, to) in TIMING_KEYS) row.put(to, day.timings[from].orEmpty())
            array.put(row)
        }
        json.put("days", array)
        return json.toString()
    }

    /** Stores a snapshot and redraws every placed widget. False when the JSON is not a version 1 snapshot. */
    fun save(context: Context, snapshotJson: String): Boolean {
        if (!isVersionOne(snapshotJson)) return false
        context.getSharedPreferences(PrayerWidgetProvider.PREFS, Context.MODE_PRIVATE)
            .edit().putString(PrayerWidgetProvider.KEY_SNAPSHOT, snapshotJson).apply()
        PrayerWidgetProvider.refreshAll(context)
        return true
    }

    /** The one call the app makes: hand over the days it holds, in the place's own zone. */
    fun save(context: Context, days: List<PrayerDay>, place: String, method: String, dhikr: List<String>): Boolean =
        save(context, snapshot(days, place, method, dhikr))

    /** Redraws from whatever is stored, for a place change or a manual refresh. */
    fun refresh(context: Context) = PrayerWidgetProvider.refreshAll(context)

    private fun isVersionOne(raw: String): Boolean = try {
        JSONObject(raw).optInt("version", 0) == VERSION
    } catch (error: Exception) {
        false
    }
}
