package eg.rafeeq.app.widget

import android.content.Context
import eg.rafeeq.app.worship.PrayerDay
import org.json.JSONArray
import org.json.JSONObject

/**
 * The widget's only door in from the app: build the snapshot the provider parses, store it, redraw.
 *
 * There is no network in the widget and no second prayer-time source: the app already holds the days it
 * fetched from AlAdhan, so it hands them over here and the widget only draws. With no known place the
 * widget shows Cairo labelled «القاهرة · افتراضي» (Ahmed 2026-12-17), never a guessed time for a
 * city it does not know, and a known city is never replaced by the default.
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
    private val TIME_HEAD = Regex("^(\\d{1,2}):(\\d{2})")

    /**
     * The writer stores a clean "HH:mm" from now on: AlAdhan's "05:12 (EET)" suffix
     * is cut here, and a value with no time head is written missing, never raw.
     * The reader stays tolerant of snapshots already stored with the suffix.
     */
    private fun cleanTime(value: String?): String =
        TIME_HEAD.find(value?.trim().orEmpty())?.value.orEmpty()

    /**
     * The snapshot JSON: version, the place and its own zone, the dhikr list, and one row per day with the
     * six times flat under the widget's own keys. Days without a real date key are dropped, never defaulted.
     */
    fun snapshot(days: List<PrayerDay>, place: String, method: String, dhikr: List<String>): String {
        // Place and zone come from the prayer place the card reads, never from the device.
        // Callers hand over that place's label; a blank one (a gov the fetch never stamped)
        // is labelled from the days' own zone instead of being written blank, and an Egypt
        // place is written with Africa/Cairo even when the days carry a device/GPS zone
        // (an emulator in America/Los_Angeles wrote place "" + that zone while the card
        // showed «القاهرة», and the widget hid 62 computed days behind NoPlace).
        val daysZone = days.firstNotNullOfOrNull { PrayerWidgetLogic.validZoneId(it.timezone.orEmpty()).ifEmpty { null } }.orEmpty()
        val cleanPlace = place.trim()
        val egyptPlace = PrayerWidgetLogic.isEgyptPlace(cleanPlace)
        val timezone = when {
            egyptPlace -> "Africa/Cairo"
            daysZone.isNotEmpty() -> daysZone
            cleanPlace.isEmpty() -> "Africa/Cairo"
            else -> ""
        }
        val placeOut = cleanPlace.ifEmpty { PrayerWidgetLogic.placeLabelForZone(timezone) }
        // No place handed over and nothing but Cairo (or no zone at all) behind the days:
        // that is the default, and it is written labelled as such, not as a known «القاهرة».
        // Blank over a foreign zone keeps that zone's city - a known place by its days.
        val isDefault = cleanPlace.isEmpty() && (daysZone.isEmpty() || daysZone == "Africa/Cairo")
        val json = JSONObject()
        json.put("version", VERSION)
        json.put("place", if (isDefault) PrayerWidgetLogic.defaultPlaceLabel() else placeOut)
        json.put("placeIsDefault", isDefault)
        json.put("method", method)
        json.put("timezone", timezone)
        json.put("dhikr", JSONArray(dhikr.filter { it.isNotBlank() }))
        val array = JSONArray()
        for (day in days) {
            if (!DATE_KEY.matches(day.dateKey)) continue
            // A day the high-latitude rule could not put in order never reaches the widget:
            // printing the provider's placeholder minute would claim a prayer nobody vouches for.
            if (!eg.rafeeq.app.worship.HighLatitude.dayUsable(day)) continue
            val row = JSONObject()
            row.put("dateKey", day.dateKey)
            row.put("hijri", day.hijri)
            for ((from, to) in TIMING_KEYS) row.put(to, cleanTime(day.timings[from]))
            array.put(row)
        }
        json.put("days", array)
        return json.toString()
    }

    /** Stores a snapshot and redraws every placed widget. False when the JSON is not a version 1 snapshot. */
    fun save(context: Context, snapshotJson: String): Boolean {
        if (!isVersionOne(snapshotJson)) return false
        // The raw door heals too: a stored snapshot handed back in with an Egypt place on a
        // device zone (or a blank place) is rewritten consistent, never stored as-is.
        val healedJson = try {
            val json = JSONObject(snapshotJson)
            val healed = PrayerWidgetLogic.healed(
                WidgetSnapshot(
                    place = json.optString("place", ""),
                    timezone = json.optString("timezone", ""),
                    isDefaultPlace = json.optBoolean("placeIsDefault", false),
                ),
                java.util.TimeZone.getDefault().id,
                // The days stay in the JSON, so healing must know they exist: without this
                // a blank place over foreign-zone days was rewritten as the Cairo default
                // while its days remained foreign wall times.
                daysPresent = (json.optJSONArray("days")?.length() ?: 0) > 0,
            )
            json.put("place", healed.place).put("timezone", healed.timezone).put("placeIsDefault", healed.isDefaultPlace).toString()
        } catch (error: Exception) {
            snapshotJson
        }
        context.getSharedPreferences(PrayerWidgetProvider.PREFS, Context.MODE_PRIVATE)
            .edit().putString(PrayerWidgetProvider.KEY_SNAPSHOT, healedJson).apply()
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
