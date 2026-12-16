package eg.rafeeq.app.worship

import eg.rafeeq.app.storage.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirror of web tests/highLatitude.test.mjs: same provider answers, same expectations. */
class HighLatitudeTest {
    private class MemoryStore : KeyValueStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String): String? = map[key]
        override fun set(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    private val tromso = mapOf(
        "Fajr" to "00:46", "Sunrise" to "00:46", "Dhuhr" to "12:46",
        "Asr" to "18:00", "Maghrib" to "00:46", "Isha" to "00:46",
    )
    private val reykjavik = mapOf(
        "Fajr" to "02:04", "Sunrise" to "02:55", "Dhuhr" to "13:29",
        "Asr" to "18:40", "Maghrib" to "00:03", "Isha" to "00:52",
    )
    private val helsinkiDay = mapOf(
        "Fajr" to "03:53", "Sunrise" to "03:53", "Dhuhr" to "13:22",
        "Asr" to "18:30", "Maghrib" to "22:52", "Isha" to "00:20",
    )

    @Test
    fun `four rules, seventh default, stored pick survives, unknown falls back`() {
        assertEquals(listOf("seventh", "middle", "angle", "nearest"), HighLatitudeRule.entries.map { it.id })
        val store = MemoryStore()
        assertEquals(HighLatitudeRule.SEVENTH, HighLatitudeRule.read(store))
        HighLatitudeRule.save(store, HighLatitudeRule.ANGLE)
        assertEquals("angle", store.map[HighLatitudeRule.KEY])
        assertEquals(HighLatitudeRule.ANGLE, HighLatitudeRule.read(store))
        assertEquals(HighLatitudeRule.SEVENTH, HighLatitudeRule.of("nonsense"))
    }

    @Test
    fun `Reykjavik after-midnight Maghrib keeps its day and needs no rule`() {
        val result = HighLatitude.apply(reykjavik, "2026-06-21", 64.13548, -21.89541, "Atlantic/Reykjavik")
        assertEquals("", result.warning)
        assertEquals("", result.applied)
        assertEquals("24:03", result.timings["Maghrib"])
        assertEquals("24:52", result.timings["Isha"])
        assertTrue(HighLatitude.orderProblems(result.timings).isEmpty())
    }

    @Test
    fun `Tromso in June warns under night-dividing rules and answers under nearest`() {
        for (rule in HighLatitudeRule.entries.filter { it != HighLatitudeRule.NEAREST }) {
            val result = HighLatitude.apply(tromso, "2026-06-21", 69.6492, 18.9553, "Europe/Oslo", rule)
            assertTrue("$rule warns", result.warning.length > 20)
            assertFalse(HighLatitude.dayUsable(PrayerDay("2026-06-21", "Europe/Oslo", result.timings, timeWarning = result.warning)))
        }
        val nearest = HighLatitude.apply(tromso, "2026-06-21", 69.6492, 18.9553, "Europe/Oslo", HighLatitudeRule.NEAREST)
        assertEquals("nearest", nearest.applied)
        assertEquals("", nearest.warning)
        assertTrue(HighLatitude.orderProblems(nearest.timings).isEmpty())
        assertEquals("12:46", nearest.timings["Dhuhr"])
        // Hanafi Asr at the nearest latitude is later than Shafi'i Asr, never earlier.
        val hanafi = HighLatitude.apply(tromso, "2026-06-21", 69.6492, 18.9553, "Europe/Oslo", HighLatitudeRule.NEAREST, asrFactor = 2)
        assertTrue(hanafi.timings["Asr"]!! > nearest.timings["Asr"]!!)
    }

    @Test
    fun `seventh and middle divide the Helsinki night and keep order`() {
        for (rule in listOf(HighLatitudeRule.SEVENTH, HighLatitudeRule.MIDDLE)) {
            val result = HighLatitude.apply(helsinkiDay, "2026-06-21", 60.1699, 24.9384, "Europe/Helsinki", rule)
            assertEquals(rule.id, result.applied)
            assertEquals("", result.warning)
            assertTrue(HighLatitude.orderProblems(result.timings).isEmpty())
        }
    }

    @Test
    fun `reduced angle lowers until the sun reaches it in London`() {
        val day = mapOf(
            "Fajr" to "04:43", "Sunrise" to "04:43", "Dhuhr" to "13:03",
            "Asr" to "17:23", "Maghrib" to "21:21", "Isha" to "22:45",
        )
        val result = HighLatitude.apply(day, "2026-06-21", 51.5074, -0.1278, "Europe/London", HighLatitudeRule.ANGLE)
        assertEquals("angle", result.applied)
        assertEquals("", result.warning)
        assertTrue(HighLatitude.orderProblems(result.timings).isEmpty())
    }

    @Test
    fun `every rule keeps an ordinary Egyptian day untouched`() {
        val day = mapOf(
            "Fajr" to "05:07", "Sunrise" to "06:31", "Dhuhr" to "11:48",
            "Asr" to "14:55", "Maghrib" to "16:55", "Isha" to "18:18",
        )
        for (rule in HighLatitudeRule.entries) {
            val result = HighLatitude.apply(day, "2026-12-10", 30.0444, 31.2357, "Africa/Cairo", rule)
            assertEquals("", result.applied)
            assertEquals("", result.warning)
            assertEquals(day, result.timings)
        }
    }
}
