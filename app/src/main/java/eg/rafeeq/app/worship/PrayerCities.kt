package eg.rafeeq.app.worship

/**
 * Port of src/utils/prayerCities.js. The governorate list and capital coordinates are the
 * legacy data, exported to PrayerCityTables by the parity generator so the two cannot drift.
 */
object PrayerCities {
    val CITIES: List<Pair<String, String>> get() = PrayerCityTables.CITIES
    val COORDS: Map<String, Pair<Double, Double>> get() = PrayerCityTables.COORDS

    fun label(city: String?): String {
        val found = CITIES.firstOrNull { it.first == city }?.second
        if (!found.isNullOrEmpty()) return found
        return city ?: ""
    }

    fun coordsOf(city: String?): Pair<Double, Double>? = city?.let { COORDS[it] }
}
