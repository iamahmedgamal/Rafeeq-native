package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.worship.PrayerDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The launch rule, run rather than read: a full cache never cancels the fetch, and a failed fetch never costs it. */
class PrayerLaunchTest {

    private fun day(key: String) = PrayerDay(
        dateKey = key,
        timezone = "Africa/Cairo",
        timings = linkedMapOf("Fajr" to "05:01", "Dhuhr" to "11:44", "Asr" to "14:58", "Maghrib" to "17:05", "Isha" to "18:20"),
        hijri = "26 Jumada II 1448",
        date = "7 Dec 2026",
        methodId = 5,
        methodName = "Egyptian General Authority of Survey",
        gov = "القاهرة",
    )

    @Test
    fun `a launch with a full cache still fetches`() {
        val store = MemoryStore()
        val cached = listOf(day("2026-12-07"), day("2026-12-08"))
        WorshipCache.saveDays(store, cached, cached[0]) { _, _ -> }
        assertEquals(2, WorshipCache.calendar(store).size)
        assertTrue(PrayerLaunch.fetches(WorshipCache.calendar(store).size))
    }

    @Test
    fun `a failed fetch leaves the cached days and the snapshot the screen shows`() {
        val store = MemoryStore()
        val cached = listOf(day("2026-12-07"), day("2026-12-08"))
        WorshipCache.saveDays(store, cached, cached[0]) { _, _ -> }
        WorshipCache.saveDays(store, emptyList(), null) { _, _ -> }
        assertEquals(listOf("2026-12-07", "2026-12-08"), WorshipCache.calendar(store).map { it.dateKey })
        assertEquals("2026-12-07", WorshipCache.snapshot(store)?.dateKey)
        assertEquals("05:01", WorshipCache.snapshot(store)?.timings?.get("Fajr"))
    }
}
