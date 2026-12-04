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

    /** Null when GPS mode is asked for without coordinates: the legacy cannot build that request either. */
    fun calendarUrl(city: String?, byGps: Boolean, lat: Double? = null, lng: Double? = null, year: Int, month: Int): String? {
        val coords = if (byGps) {
            if (lat != null && lng != null && lat.isFinite() && lng.isFinite()) lat to lng else null
        } else {
            PrayerCities.coordsOf(city ?: "Cairo")
        }
        val params = StringBuilder("month=$month&year=$year")
        if (!byGps) params.append("&method=5")
        val path = if (coords != null) {
            params.append("&latitude=${coords.first}&longitude=${coords.second}")
            "calendar"
        } else {
            if (byGps) return null
            params.append("&city=${enc(city ?: "Cairo")}&country=Egypt")
            "calendarByCity"
        }
        return "$BASE/$path?$params"
    }
}
