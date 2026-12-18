package eg.rafeeq.app.worship

import eg.rafeeq.app.storage.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrSchoolTest {
    private class MemoryStore : KeyValueStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String): String? = map[key]
        override fun set(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    @Test
    fun `default is Shafi factor 1, Hanafi is factor 2, unknown falls back to Shafi`() {
        val store = MemoryStore()
        assertEquals(AsrSchool.SHAFI, AsrSchool.read(store))
        assertEquals(1, AsrSchool.SHAFI.shadowFactor)
        assertEquals(2, AsrSchool.HANAFI.shadowFactor)
        assertEquals(AsrSchool.SHAFI, AsrSchool.of("nonsense"))
        AsrSchool.save(store, AsrSchool.HANAFI)
        assertEquals(AsrSchool.HANAFI, AsrSchool.read(store))
        assertEquals("hanafi", store.map[AsrSchool.KEY])
    }

    @Test
    fun `only Hanafi adds the provider school parameter, default URL unchanged`() {
        val shafi = PrayerTimesUrl.calendarUrl("Cairo", false, year = 2026, month = 12)!!
        val hanafi = PrayerTimesUrl.calendarUrl("Cairo", false, year = 2026, month = 12, asrSchool = AsrSchool.HANAFI)!!
        assertFalse(shafi.contains("school="))
        assertTrue(hanafi.contains("&school=1"))
        assertEquals(shafi, hanafi.replace("&school=1", ""))
    }
}
