package eg.rafeeq.app.worship

import eg.rafeeq.app.core.GeoFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The three shapes the web's prayerLocation has, and the lists the picker offers. */
class PrayerPickerTest {

    @Test
    fun `a device fix sends coordinates and no method`() {
        val place = PrayerPicker.resolve("", "", "", GeoFix(24.7136, 46.6753))
        assertTrue(place.byCoords)
        assertEquals(24.7136, place.latitude!!, 0.0)
        assertEquals(46.6753, place.longitude!!, 0.0)
        assertNull(place.method)
        assertNull(place.city)
    }

    @Test
    fun `an Egyptian governorate keeps the Survey Authority method`() {
        val place = PrayerPicker.resolve("", "", "Giza", null)
        assertFalse(place.byCoords)
        assertEquals(5, place.method)
        assertEquals("Giza", place.city)
    }

    @Test
    fun `a city picked under a country sends that country's method and the city's coordinates`() {
        val place = PrayerPicker.resolve("SA", "\u0627\u0644\u0631\u064a\u0627\u0636", "", null)
        assertTrue(place.byCoords)
        assertEquals(24.68773, place.latitude!!, 0.0)
        assertEquals(46.72185, place.longitude!!, 0.0)
        assertEquals(4, place.method)
        assertEquals("\u0627\u0644\u0631\u064a\u0627\u0636", place.city)
    }

    @Test
    fun `a country with no city picked uses its own row`() {
        val place = PrayerPicker.resolve("SA", "", "", null)
        assertEquals(21.49012, place.latitude!!, 0.0)
        assertEquals(39.18624, place.longitude!!, 0.0)
        assertEquals(4, place.method)
        assertEquals("\u062c\u062f\u0629", place.city)
    }

    @Test
    fun `a country with no city list is offered by its own city and says so`() {
        // Iceland ships no city list; Britain does, so it is the wrong example for this rule.
        assertTrue(PrayerPicker.showsNoCityListNote("IS"))
        assertFalse(PrayerPicker.showsCities("IS"))
        assertTrue(PrayerPicker.showsCities("GB"))
        val place = PrayerPicker.resolve("IS", "", "", null)
        assertEquals(3, place.method)
        assertEquals(64.13548, place.latitude!!, 0.0)
    }

    @Test
    fun `the governorate list belongs to Egypt and the city list to everyone else`() {
        assertTrue(PrayerPicker.showsGovernorates(""))
        assertTrue(PrayerPicker.showsGovernorates("EG"))
        assertFalse(PrayerPicker.showsGovernorates("SA"))
        assertTrue(PrayerPicker.showsCities("SA"))
        assertFalse(PrayerPicker.showsCities("EG"))
    }

    @Test
    fun `the country list starts with the device option and Egypt, then every other country`() {
        val options = PrayerPicker.countryOptions()
        assertEquals("" to "\u062d\u0633\u0628 \u0645\u0648\u0642\u0639\u064a", options[0])
        assertEquals("EG" to "\u0645\u0635\u0631 (\u0645\u062d\u0627\u0641\u0638\u0627\u062a \u0648\u0645\u062f\u0646)", options[1])
        assertEquals(PrayerCountryTables.COUNTRIES.size + 1, options.size)
        assertFalse(options.any { it.first == "EG" && options.indexOf(it) > 1 })
    }

    @Test
    fun `the city list under a country starts with the country row's own city`() {
        val options = PrayerPicker.cityOptions("SA")
        assertEquals("" to "\u062c\u062f\u0629", options[0])
        assertEquals(4, options.size)
        assertEquals("\u0627\u0644\u0631\u064a\u0627\u0636", options[1].first)
    }

    @Test
    fun `the place line names the country and the city, never a bare coordinate`() {
        assertEquals("\u0627\u0644\u0633\u0639\u0648\u062f\u064a\u0629 \u00b7 \u0627\u0644\u0631\u064a\u0627\u0636", PrayerPicker.placeLabel("SA", "\u0627\u0644\u0631\u064a\u0627\u0636", "", false))
        assertEquals("\u0627\u0644\u0633\u0639\u0648\u062f\u064a\u0629 \u00b7 \u062c\u062f\u0629", PrayerPicker.placeLabel("SA", "", "", false))
        assertEquals("\u0645\u0635\u0631 \u00b7 \u0627\u0644\u062c\u064a\u0632\u0629", PrayerPicker.placeLabel("", "", "Giza", false))
        assertEquals("\u062d\u0633\u0628 \u0645\u0648\u0642\u0639 \u0627\u0644\u062c\u0647\u0627\u0632", PrayerPicker.placeLabel("", "", "", true))
    }

    @Test
    fun `an unknown stored country code falls back instead of crashing`() {
        val place = PrayerPicker.resolve("XX", "Nowhere", "", null)
        assertFalse(place.byCoords)
        assertEquals(5, place.method)
        assertEquals("Cairo", place.city)
    }

    @Test
    fun `every country resolves to real coordinates and a method`() {
        for (row in PrayerCountryTables.COUNTRIES) {
            // Egypt is the governorate path, not a country pick; it is covered by its own test above.
            if (row.code == "EG") continue
            val place = PrayerPicker.resolve(row.code, "", "", null)
            assertTrue("${row.code} is not a coordinate request", place.byCoords)
            assertTrue("${row.code} has no latitude", place.latitude!!.isFinite() && place.latitude!! in -90.0..90.0)
            assertTrue("${row.code} has no longitude", place.longitude!!.isFinite() && place.longitude!! in -180.0..180.0)
            assertEquals("${row.code} method", row.method, place.method)
        }
    }
}
