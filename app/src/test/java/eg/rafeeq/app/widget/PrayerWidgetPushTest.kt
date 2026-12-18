package eg.rafeeq.app.widget

import eg.rafeeq.app.worship.PrayerDay
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The snapshot writer, proved on the exact device failure: place "" and timezone
 * America/Los_Angeles (the emulator's zone) over days the card showed as Cairo,
 * which hid every computed day behind «افتح رفيق عشان نعرف مكانك».
 */
class PrayerWidgetPushTest {

    private fun day(timezone: String?) = PrayerDay(
        dateKey = "2026-12-17",
        timezone = timezone,
        timings = mapOf(
            "Fajr" to "05:12", "Sunrise" to "06:45", "Dhuhr" to "11:51",
            "Asr" to "14:39", "Maghrib" to "16:58", "Isha" to "18:21",
        ),
    )

    private fun written(days: List<PrayerDay>, place: String): JSONObject =
        JSONObject(PrayerWidgetPush.snapshot(days, place, "الهيئة المصرية العامة للمساحة", listOf("ذكر")))

    @Test
    fun `an Egypt place is written with Africa Cairo, never the device zone`() {
        val json = written(listOf(day("America/Los_Angeles")), "القاهرة")
        assertEquals("القاهرة", json.getString("place"))
        assertEquals("Africa/Cairo", json.getString("timezone"))
        val labelled = written(listOf(day("America/Los_Angeles")), "مصر · القاهرة")
        assertEquals("Africa/Cairo", labelled.getString("timezone"))
    }

    @Test
    fun `every Egypt label is written with Africa Cairo over Los Angeles days`() {
        // Governorate labels and the English forms the language switch writes used to slip
        // past the old «القاهرة»/«مصر» check and keep the days' America/Los_Angeles zone.
        for (place in listOf("الجيزة", "الإسكندرية", "مصر · الجيزة", "Cairo", "Egypt · Cairo", "Giza")) {
            val json = written(listOf(day("America/Los_Angeles")), place)
            assertEquals(place, json.getString("place"))
            assertEquals("Africa/Cairo", json.getString("timezone"))
        }
    }

    @Test
    fun `a blank place is labelled from the days own zone, any zone`() {
        val json = written(listOf(day("America/Los_Angeles")), "")
        assertEquals("Los Angeles", json.getString("place"))
        assertEquals("America/Los_Angeles", json.getString("timezone"))
        assertEquals(false, json.getBoolean("placeIsDefault"))
        // Blank over Cairo-zone days is the default, written labelled as such: the widget
        // was never told a place, so it must not claim a known «القاهرة».
        val cairo = written(listOf(day("Africa/Cairo")), "  ")
        assertEquals("القاهرة · افتراضي", cairo.getString("place"))
        assertEquals("Africa/Cairo", cairo.getString("timezone"))
        assertEquals(true, cairo.getBoolean("placeIsDefault"))
    }

    @Test
    fun `a known world city is never replaced by the Cairo default`() {
        // Substring matching used to force these onto Africa/Cairo: مصراتة contains مصر,
        // and الصحراء الغربية / تيمور الشرقية contain governorate labels.
        val misrata = written(listOf(day("Africa/Tripoli")), "ليبيا · مصراتة")
        assertEquals("ليبيا · مصراتة", misrata.getString("place"))
        assertEquals("Africa/Tripoli", misrata.getString("timezone"))
        val sahara = written(listOf(day("Africa/El_Aaiun")), "الصحراء الغربية · العيون")
        assertEquals("Africa/El_Aaiun", sahara.getString("timezone"))
        val timor = written(listOf(day("Asia/Dili")), "تيمور الشرقية · ديلي")
        assertEquals("Asia/Dili", timor.getString("timezone"))
    }

    @Test
    fun `a missing or invented zone falls back to the card default only with no foreign place`() {
        val noZone = written(listOf(day(null)), "")
        assertEquals("القاهرة · افتراضي", noZone.getString("place"))
        assertEquals("Africa/Cairo", noZone.getString("timezone"))
        assertEquals(true, noZone.getBoolean("placeIsDefault"))
        val invented = written(listOf(day("Not/AZone")), "السعودية · الرياض")
        assertEquals("السعودية · الرياض", invented.getString("place"))
        assertEquals("", invented.getString("timezone"))
        val foreign = written(listOf(day("Asia/Riyadh")), "السعودية · الرياض")
        assertEquals("Asia/Riyadh", foreign.getString("timezone"))
    }

    @Test
    fun `a stored time is the clock alone, with the zone kept in its own field`() {
        // The provider hands the time with its zone («05:12 (EET)»); the snapshot keeps the clock
        // clean and the zone in "timezone", and the reader still accepts the old shape.
        val provider = PrayerDay(
            dateKey = "2026-12-17",
            timezone = "Africa/Cairo",
            timings = mapOf(
                "Fajr" to "05:12 (EET)", "Sunrise" to "06:44 (EET)", "Dhuhr" to "11:51 (EET)",
                "Asr" to "14:39 (EET)", "Maghrib" to "16:58 (EET)", "Isha" to "18:21 (EET)",
            ),
        )
        val json = written(listOf(provider), "مصر · القاهرة")
        assertEquals("Africa/Cairo", json.getString("timezone"))
        val row = json.getJSONArray("days").getJSONObject(0)
        assertEquals("05:12", row.getString("fajr"))
        assertEquals("18:21", row.getString("isha"))
        assertEquals(false, row.toString().contains("(EET)"))
    }
}
