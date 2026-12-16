package eg.rafeeq.app.worship

import eg.rafeeq.app.core.GeoFix
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Where the times are computed for, resolved the way the web app resolves it.
 *
 * The web's `prayerLocation` (src/utils/prayerSchedule.js:46-63) has exactly three shapes, and this is those three:
 * a country picked from the list sends that country's own method with the coordinates of the picked city (or of the
 * country row when no city was picked); a device fix sends the fix and no method, so the provider applies the method
 * of the country the person is in; and an Egyptian governorate sends the governorate name, which the legacy path
 * answers with the Egyptian Survey Authority method.
 *
 * A country pick therefore travels the coordinate path, which is why it never meets the Cairo-only timezone check.
 */
data class PrayerPlace(
    val byCoords: Boolean,
    val latitude: Double?,
    val longitude: Double?,
    val method: Int?,
    /** The city name the request carries; null when the request is a device fix. */
    val city: String?,
)

object PrayerPicker {
    /** The web app's own keys, so a store carried over from the old app resumes on the same country. */
    const val COUNTRY_KEY = "rafeeq_prayer_country"
    const val COUNTRY_CITY_KEY = "rafeeq_prayer_country_city"

    /** "" is «حسب موقعي», "EG" is Egypt (governorates), and every other value is a country code. */
    fun countryOptions(): List<Pair<String, String>> =
        listOf("" to WorshipChrome.tr("حسب موقعي"), EGYPT to WorshipChrome.tr("مصر (محافظات ومدن)")) +
            PrayerCountryTables.COUNTRIES.filter { it.code != EGYPT }.map { it.code to it.name }

    /** The governorate select belongs to Egypt alone: its list is Egyptian and can only be answered wrongly elsewhere. */
    fun showsGovernorates(countryCode: String): Boolean = countryCode.isEmpty() || countryCode == EGYPT

    fun showsCities(countryCode: String): Boolean = isForeign(countryCode) && PrayerCountryTables.cities(countryCode).isNotEmpty()

    /** True for a country the app can only offer by its own largest city, so the screen says so instead of guessing. */
    fun showsNoCityListNote(countryCode: String): Boolean = isForeign(countryCode) && PrayerCountryTables.cities(countryCode).isEmpty()

    /** The city options: the country row's own city first, then the cities it ships (the web does the same). */
    fun cityOptions(countryCode: String): List<Pair<String, String>> {
        val row = PrayerCountryTables.country(countryCode) ?: return emptyList()
        return listOf("" to row.city) + PrayerCountryTables.cities(countryCode).map { it.ar to it.ar }
    }

    /** The place line under the times: «السعودية · الرياض», «مصر · القاهرة», or the device's own label. */
    fun placeLabel(countryCode: String, countryCity: String, governorate: String, fromDevice: Boolean): String = when {
        isForeign(countryCode) -> {
            val row = PrayerCountryTables.country(countryCode)
            val city = countryCity.ifBlank { row?.city.orEmpty() }
            listOfNotNull(row?.name, city.ifBlank { null }).joinToString(" · ")
        }
        fromDevice -> WorshipChrome.tr("حسب موقع الجهاز")
        else -> WorshipChrome.tr("مصر · ") + PrayerCities.label(governorate.ifBlank { "Cairo" })
    }

    fun resolve(countryCode: String, countryCity: String, governorate: String, fix: GeoFix?): PrayerPlace = when {
        // A stored code the table no longer knows (corrupt store, a country
        // dropped from the table) must not crash home/worship on every open:
        // it falls through to the governorate/Cairo shape below.
        isForeign(countryCode) && PrayerCountryTables.country(countryCode) != null -> {
            val row = PrayerCountryTables.country(countryCode)!!
            val coords = PrayerCountryTables.coordsOf(countryCode, countryCity)
            PrayerPlace(true, coords?.first, coords?.second, row.method, if (countryCity.isBlank()) row.city else countryCity)
        }
        fix != null && governorate.isBlank() -> PrayerPlace(true, fix.lat, fix.lng, null, null)
        else -> PrayerPlace(false, null, null, 5, governorate.ifBlank { "Cairo" })
    }

    private const val EGYPT = "EG"
    private fun isForeign(code: String) = code.isNotEmpty() && code != EGYPT
}
