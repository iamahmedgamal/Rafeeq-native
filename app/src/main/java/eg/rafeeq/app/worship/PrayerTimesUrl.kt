package eg.rafeeq.app.worship

/**
 * The AlAdhan query the legacy app builds in src/utils/prayerCalendar.js:44-57.
 * Manual Egyptian cities use the Egyptian Survey Authority method (5) and the city's coordinates;
 * GPS mode omits the method so AlAdhan applies the method of the country the person is in.
 */
object PrayerTimesUrl {
    const val BASE = "https://api.aladhan.com/v1"

    private fun enc(value: String): String =
        value.replace("%", "%25").replace(" ", "%20").replace("&", "%26").replace("=", "%3D").replace("?", "%3F").replace("#", "%23")

    /** JS String(number): 30.0 prints "30", 30.0444 prints "30.0444". The query has to match the web's byte for byte. */
    private fun num(d: Double) = if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString() else d.toString()

    /**
     * Null when GPS mode is asked for without coordinates: the legacy cannot build that request either.
     *
     * [method] is the calculation method a picked country brings with it - the method the provider itself applies
     * there, taken from its own answer for that country. A country pick is sent as coordinates plus that method,
     * exactly as the web app sends it (src/utils/prayerCalendar.js), which is why it takes the coordinate path and
     * not the Egyptian city-name one.
     */
    fun calendarUrl(city: String?, byGps: Boolean, lat: Double? = null, lng: Double? = null, year: Int, month: Int, method: Int? = null, asrSchool: AsrSchool = AsrSchool.SHAFI): String? {
        val coords = if (byGps) {
            if (lat != null && lng != null && lat.isFinite() && lng.isFinite()) lat to lng else null
        } else {
            PrayerCities.coordsOf(city ?: "Cairo")
        }
        val params = StringBuilder("month=$month&year=$year")
        // A picked country's own method wins; an Egyptian city keeps the Survey Authority method; GPS mode sends
        // none, so the provider applies the method of the country the person is in.
        val chosen = method ?: if (!byGps) 5 else null
        if (chosen != null) params.append("&method=$chosen")
        // Asr school is the person's explicit pick (AsrSchool.kt). Shafi'i is the provider's own
        // default, so only Hanafi is sent and the default request stays exactly what it was.
        if (asrSchool == AsrSchool.HANAFI) params.append("&school=1")
        val path = if (coords != null) {
            params.append("&latitude=${num(coords.first)}&longitude=${num(coords.second)}")
            "calendar"
        } else {
            if (byGps) return null
            params.append("&city=${enc(city ?: "Cairo")}&country=Egypt")
            "calendarByCity"
        }
        return "$BASE/$path?$params"
    }
}
