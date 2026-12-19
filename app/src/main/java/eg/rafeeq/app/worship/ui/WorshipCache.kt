package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.worship.Khatma
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.PrayerDay
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads the legacy localStorage shapes back into the app's own types. The keys and the JSON shapes
 * are the ones the old WebView wrote (src/utils/prayerSchedule.js), so an imported store resumes
 * where the old app left off. Android-only: org.json is not available in the pure-logic gate.
 */
object WorshipCache {
    const val SNAPSHOT_KEY = "rafeeq_prayer_times"
    const val CALENDAR_KEY = "rfq_prayer_calendar"
    const val PRAYER_LOG_KEY = "rfq_prayer_log"
    const val CITY_KEY = "rafeeq_prayer_city"
    const val CITY_MODE_KEY = "rafeeq_prayer_city_mode"
    const val KHATMA_REMIND_KEY = "rfq_khatmah_remind"
    const val KHATMA_DAYS_KEY = "rfq_khatmah_days"
    const val KHATMA_DONE_KEY = "rfq_khatmah_done"
    const val TASBEEH_COUNT_KEY = "rfq_tasbeeh_count"
    const val TASBEEH_TARGET_KEY = "rfq_tasbeeh_target"
    const val DHIKR_COUNTS_KEY = "rfq_dhikr_counts"

    private fun parseDay(o: JSONObject?): PrayerDay? {
        if (o == null) return null
        val dateKey = o.optString("dateKey").ifBlank { o.optString("date") }
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateKey)) return null
        val timings = LinkedHashMap<String, String>()
        val t = o.optJSONObject("timings")
        // TIMES_LIST, not PRAYER_KEYS: the cache stores all six rows, sunrise included, and a reader that
        // only accepts the five fard turns الشروق back into a dash on the next launch.
        if (t != null) for ((k, _) in PrayerCalendar.TIMES_LIST) {
            val v = t.optString(k)
            if (v.isNotBlank()) timings[k] = v
        }
        val method = o.optJSONObject("method")
        return PrayerDay(
            dateKey = dateKey,
            timezone = o.optString("timezone").ifBlank { null },
            timings = timings,
            hijri = o.optString("hijri"),
            date = o.optString("dateReadable").ifBlank { o.optString("date") },
            methodId = if (method != null && method.has("id") && !method.isNull("id")) {
                method.optInt("id")
            } else null,
            methodName = method?.optString("name") ?: "",
            gov = o.optString("gov"),
            highLatitude = o.optString("highLatitude"),
            timeWarning = o.optString("timeWarning")
        )
    }

    fun snapshot(kv: KeyValueStore): PrayerDay? = try {
        parseDay(JSONObject(kv.get(SNAPSHOT_KEY) ?: "null"))
    } catch (e: Exception) { null }

    fun calendar(kv: KeyValueStore): List<PrayerDay> = try {
        val a = JSONArray(kv.get(CALENDAR_KEY) ?: "[]")
        (0 until a.length()).mapNotNull { parseDay(a.optJSONObject(it)) }
    } catch (e: Exception) { emptyList() }

    fun prayerLog(kv: KeyValueStore): Map<String, Map<String, Boolean>> = try {
        val o = JSONObject(kv.get(PRAYER_LOG_KEY) ?: "{}")
        o.keys().asSequence().associateWith { key ->
            val day = o.optJSONObject(key) ?: return@associateWith emptyMap<String, Boolean>()
            PrayerCalendar.PRAYER_KEYS.associateWith { day.optBoolean(it, false) }
        }
    } catch (e: Exception) { emptyMap() }

    fun savePrayerLog(kv: KeyValueStore, log: Map<String, Map<String, Boolean>>) {
        val o = JSONObject()
        for ((day, marks) in log) {
            val d = JSONObject()
            for ((k, v) in marks) if (v) d.put(k, true)
            o.put(day, d)
        }
        kv.set(PRAYER_LOG_KEY, o.toString())
    }

    /** rfq_khatmah_done is an object {yyyy-MM-dd: true}, newest 400 kept (Worship.jsx:145-148). */
    fun khatmaDays(kv: KeyValueStore): Set<String> = try {
        val o = JSONObject(kv.get(KHATMA_DONE_KEY) ?: "{}")
        o.keys().asSequence().filter { o.optBoolean(it, false) }.toSet()
    } catch (e: Exception) { emptySet() }

    fun saveKhatmaDays(kv: KeyValueStore, days: Set<String>) {
        val o = JSONObject()
        for (day in days.sorted().takeLast(400)) o.put(day, true)
        kv.set(KHATMA_DONE_KEY, o.toString())
    }

    /** rfq_khatmah_days is the plan length in days (15/30/60). */
    fun khatmaPlan(kv: KeyValueStore): Int = kv.get(KHATMA_DAYS_KEY)?.toIntOrNull()?.takeIf { it in Khatma.PLANS } ?: 30
    fun saveKhatmaPlan(kv: KeyValueStore, days: Int) = kv.set(KHATMA_DAYS_KEY, days.toString())

    /** The daily reminder time, "HH:MM", or empty when there is none (Worship.jsx:1316, key rfq_khatmah_remind). */
    fun khatmaRemind(kv: KeyValueStore): String =
        (kv.get(KHATMA_REMIND_KEY) ?: "").trim().takeIf { Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(it) } ?: ""

    fun saveKhatmaRemind(kv: KeyValueStore, time: String) {
        val clean = time.trim()
        if (Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(clean)) kv.set(KHATMA_REMIND_KEY, clean) else kv.remove(KHATMA_REMIND_KEY)
    }

    /** {day: yyyy-MM-dd, counts: {dhikrId: n}} - the legacy resets the whole map when the Cairo day changes. */
    fun dhikrCounts(kv: KeyValueStore, todayKey: String): Map<String, Int> = try {
        val o = JSONObject(kv.get(DHIKR_COUNTS_KEY) ?: "{}")
        if (o.optString("day") != todayKey) emptyMap() else {
            val c = o.optJSONObject("counts") ?: JSONObject()
            c.keys().asSequence().associateWith { c.optInt(it, 0) }
        }
    } catch (e: Exception) { emptyMap() }

    fun saveDhikrCounts(kv: KeyValueStore, todayKey: String, counts: Map<String, Int>) {
        val c = JSONObject()
        for ((k, v) in counts) if (v > 0) c.put(k, v)
        kv.set(DHIKR_COUNTS_KEY, JSONObject().put("day", todayKey).put("counts", c).toString())
    }

    /** prayerCityPreference() in prayerSchedule.js: manual, or a non-default city, means "use the city". */
    fun cityPreference(kv: KeyValueStore): String {
        val city = kv.get(CITY_KEY) ?: "Cairo"
        val mode = kv.get(CITY_MODE_KEY) ?: ""
        return if (mode == "manual" || (mode.isEmpty() && city != "Cairo")) city else ""
    }

    /** One cached day in the legacy snapshot shape. Built with JSONObject so a
     * quote, backslash or newline in a provider string cannot break the JSON. */
    private fun dayJson(day: PrayerDay): String {
        // TIMES_LIST, not PRAYER_KEYS: sunrise is cached too, or it vanishes on the next launch.
        val timings = JSONObject()
        for ((k, _) in PrayerCalendar.TIMES_LIST) day.timings[k]?.let { timings.put(k, it) }
        val o = JSONObject()
        o.put("dateKey", day.dateKey)
        day.timezone?.let { o.put("timezone", it) }
        o.put("timings", timings)
        o.put("hijri", day.hijri)
        o.put("dateReadable", day.date)
        o.put("gov", day.gov)
        // parseDay reads method.id and method.name back out, so the writer has to put them in, or the method
        // line goes blank on the first launch after a cache restore.
        if (day.methodId != null) {
            o.put("method", JSONObject().put("id", day.methodId).put("name", day.methodName))
        }
        if (day.highLatitude.isNotBlank()) o.put("highLatitude", day.highLatitude)
        if (day.timeWarning.isNotBlank()) o.put("timeWarning", day.timeWarning)
        return o.toString()
    }

    /**
     * The one writer of fetched times. Everything that stores a fetch comes through here: the snapshot the screens
     * read, the calendar the offline days come from, and then the widget, in that order. An empty list writes
     * nothing at all and never calls the widget, so a failed fetch cannot leave the widget on a day the app never
     * saw, and cannot move it off the last day it did.
     */
    fun saveDays(
        kv: KeyValueStore,
        days: List<PrayerDay>,
        snapshot: PrayerDay?,
        push: (List<PrayerDay>, PrayerDay?) -> Unit,
    ) {
        if (days.isEmpty()) return
        val sorted = days.sortedBy { it.dateKey }
        // Build both payloads before writing either, so a failure cannot
        // leave a new snapshot beside a stale calendar (or no widget push).
        val snapshotJson = snapshot?.let { dayJson(it) }
        val array = JSONArray()
        for (day in sorted) array.put(JSONObject(dayJson(day)))
        val calendarJson = array.toString()
        if (snapshotJson != null) kv.set(SNAPSHOT_KEY, snapshotJson)
        kv.set(CALENDAR_KEY, calendarJson)
        push(sorted, snapshot)
    }
}
