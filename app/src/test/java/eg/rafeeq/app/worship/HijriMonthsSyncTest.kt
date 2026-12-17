package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HijriMonthsSyncTest {
    @Test fun publishedRowExtendsTableWithoutRelease() {
        val rows = HijriMonthsSync.parseRows(
            """[{"hy":1448,"hm":8,"start":"2027-01-09","source":"https://www.dar-alifta.org/x",
               "sourceKind":"announced","confirmedBy":"watcher","confirmedAt":"2027-01-08T18:00:00Z"}]"""
        )!!
        assertEquals(1, rows.size)
        HijriEgypt.setPublished(rows)
        try {
            val day = HijriEgypt.dayFor("2027-01-09")
            assertEquals(1, day?.day); assertEquals(8, day?.month); assertTrue(day!!.resolved)
        } finally { HijriEgypt.setPublished(emptyList()) }
    }

    @Test fun announcedWithoutSourceIsDropped() {
        val rows = HijriMonthsSync.parseRows(
            """[{"hy":1448,"hm":8,"start":"2027-01-09","source":"",
               "sourceKind":"announced","confirmedBy":"watcher","confirmedAt":"2027-01-08T18:00:00Z"}]"""
        )!!
        assertTrue(rows.isEmpty())
    }

    @Test fun manualBeatsAnnouncedForSameMonth() {
        val announced = HijriEgypt.Start(1448, 8, "2027-01-09", "https://www.dar-alifta.org/x", "announced", 2000)
        val manual = HijriEgypt.Start(1448, 8, "2027-01-10", "", "manual", 1000)
        val merged = HijriEgypt.mergedStarts(listOf(announced, manual))
        assertEquals("2027-01-10", merged.first { it.hy == 1448 && it.hm == 8 }.start)
    }

    @Test fun garbagePayloadIsNull() {
        assertNull(HijriMonthsSync.parseRows("not json"))
        assertNull(HijriMonthsSync.parseRows(null))
    }
}
