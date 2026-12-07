package eg.rafeeq.app.worship

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The generated table against the fixture the generator wrote from the web app's own data files.
 *
 * Both come out of the same run of gen-prayer-countries.mjs, so this cannot prove the data is right - the web app
 * already does that. It proves nobody has edited the Kotlin by hand since it was generated, which is the failure
 * mode a table of 250 countries and 132 city names invites.
 */
class PrayerCountryTablesTest {

    private val fixture: JSONObject by lazy {
        val stream = javaClass.getResourceAsStream("/prayer-country-tables.json")
            ?: error("prayer-country-tables.json is missing from the test resources")
        JSONObject(stream.bufferedReader().readText())
    }

    @Test
    fun `the table records the exact source bytes it was generated from`() {
        val sources = fixture.getJSONObject("sources")
        assertEquals(sources.getString("countries"), PrayerCountryTables.SOURCE_PRAYER_COUNTRIES)
        assertEquals(sources.getString("cities"), PrayerCountryTables.SOURCE_PRAYER_COUNTRY_CITIES)
    }

    @Test
    fun `every country row matches the source`() {
        val rows = fixture.getJSONArray("countries")
        assertEquals(rows.length(), PrayerCountryTables.COUNTRIES.size)
        for (i in 0 until rows.length()) {
            val want = rows.getJSONObject(i)
            val got = PrayerCountryTables.COUNTRIES[i]
            assertEquals(want.getString("code"), got.code)
            assertEquals(want.getString("name"), got.name)
            assertEquals(want.getDouble("lat"), got.lat, 0.0)
            assertEquals(want.getDouble("lng"), got.lng, 0.0)
            assertEquals(want.getInt("method"), got.method)
            assertEquals(want.getString("city"), got.city)
            assertEquals(want.getBoolean("nameUnsourced"), got.nameUnsourced)
        }
    }

    @Test
    fun `every city row matches the source, name for name`() {
        val groups = fixture.getJSONObject("cities")
        assertEquals(groups.length(), PrayerCountryTables.CITIES.size)
        for (code in groups.keys()) {
            val rows = groups.getJSONArray(code)
            val got = PrayerCountryTables.cities(code)
            assertEquals("city count for $code", rows.length(), got.size)
            for (i in 0 until rows.length()) {
                val want = rows.getJSONObject(i)
                assertEquals(want.getString("ar"), got[i].ar)
                assertEquals(want.getString("en"), got[i].en)
                assertEquals(want.getDouble("lat"), got[i].lat, 0.0)
                assertEquals(want.getDouble("lng"), got[i].lng, 0.0)
            }
        }
    }

    @Test
    fun `a country with a city list offers its row plus its cities`() {
        val sa = PrayerCountryTables.country("SA")!!
        assertEquals("\u0627\u0644\u0633\u0639\u0648\u062f\u064a\u0629", sa.name)
        assertEquals(3, PrayerCountryTables.cities("SA").size)
        assertEquals("\u0627\u0644\u0631\u064a\u0627\u0636", PrayerCountryTables.city("SA", "\u0627\u0644\u0631\u064a\u0627\u0636")!!.ar)
        assertTrue(PrayerCountryTables.city("SA", "\u0627\u0644\u0642\u0627\u0647\u0631\u0629") == null)
    }
}
