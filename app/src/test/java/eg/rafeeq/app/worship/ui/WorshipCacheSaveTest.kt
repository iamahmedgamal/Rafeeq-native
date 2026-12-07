package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.worship.PrayerDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The single writer: one fetch in, cache plus widget out; a failed fetch writes nothing at all. */
class WorshipCacheSaveTest {

    private fun day(key: String, fajr: String = "05:01") = PrayerDay(
        dateKey = key,
        timezone = "Asia/Riyadh",
        timings = linkedMapOf(
            "Fajr" to fajr, "Sunrise" to "06:20", "Dhuhr" to "11:44",
            "Asr" to "14:58", "Maghrib" to "17:05", "Isha" to "18:20",
        ),
        hijri = "1 Ramadan 1447",
        date = "20 Feb 2026",
        methodId = 4,
        methodName = "\u0623\u0645 \u0627\u0644\u0642\u0631\u0649 \u0628\u0645\u0643\u0629 \u0627\u0644\u0645\u0643\u0631\u0645\u0629",
        gov = "\u0627\u0644\u0633\u0639\u0648\u062f\u064a\u0629 \u00b7 \u0627\u0644\u0631\u064a\u0627\u0636",
    )

    @Test
    fun aGoodFetchWritesBothKeysAndPushesOnce() {
        val store = MemoryStore()
        val pushes = mutableListOf<List<PrayerDay>>()
        val days = listOf(day("2026-02-21", "05:02"), day("2026-02-20"))
        WorshipCache.saveDays(store, days, days[1]) { fresh, _ -> pushes += fresh }
        assertTrue(store.map.containsKey(WorshipCache.SNAPSHOT_KEY))
        assertTrue(store.map.containsKey(WorshipCache.CALENDAR_KEY))
        assertEquals(1, pushes.size)
        assertEquals(2, pushes[0].size)
        assertEquals("2026-02-20", pushes[0][0].dateKey)
        assertEquals(2, WorshipCache.calendar(store).size)
    }

    @Test
    fun theSnapshotRoundTripsThroughTheReader() {
        val store = MemoryStore()
        val snapshot = day("2026-02-20")
        WorshipCache.saveDays(store, listOf(snapshot), snapshot) { _, _ -> }
        val read = WorshipCache.snapshot(store)!!
        assertEquals("2026-02-20", read.dateKey)
        assertEquals("Asia/Riyadh", read.timezone)
        assertEquals("05:01", read.timings["Fajr"])
        assertEquals("06:20", read.timings["Sunrise"])
        assertEquals(4, read.methodId)
        assertEquals(snapshot.methodName, read.methodName)
        assertEquals(snapshot.gov, read.gov)
        assertEquals("20 Feb 2026", read.date)
        assertEquals("1 Ramadan 1447", read.hijri)
    }

    @Test
    fun aFailedFetchWritesNothingAndNeverPushes() {
        val store = MemoryStore()
        var calls = 0
        WorshipCache.saveDays(store, emptyList(), null) { _, _ -> calls++ }
        assertTrue(store.map.isEmpty())
        assertEquals(0, calls)
        assertNull(WorshipCache.snapshot(store))
        assertTrue(WorshipCache.calendar(store).isEmpty())
    }

    @Test
    fun aFailedFetchLeavesTheLastGoodDayAndTheWidgetAlone() {
        val store = MemoryStore()
        val good = day("2026-02-20")
        var pushes = 0
        WorshipCache.saveDays(store, listOf(good), good) { _, _ -> pushes++ }
        val afterGood = store.map.toMap()
        WorshipCache.saveDays(store, emptyList(), null) { _, _ -> pushes++ }
        assertEquals(1, pushes)
        assertEquals(afterGood, store.map)
        assertEquals("2026-02-20", WorshipCache.snapshot(store)!!.dateKey)
    }
}
