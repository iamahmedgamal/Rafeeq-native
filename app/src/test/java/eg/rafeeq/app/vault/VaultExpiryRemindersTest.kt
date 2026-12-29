package eg.rafeeq.app.vault

import eg.rafeeq.app.core.DailyNotifier
import eg.rafeeq.app.storage.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class VaultExpiryRemindersTest {
    private class Mem : KeyValueStore {
        val m = mutableMapOf<String, String>()
        override fun get(key: String) = m[key]
        override fun set(key: String, value: String) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
    }
    private class Fake : DailyNotifier {
        val armed = mutableMapOf<Int, Pair<Long, String>>()
        override fun scheduleDaily(id: Int, hour: Int, minute: Int, title: String, body: String) = false
        override fun scheduleOnce(id: Int, atMillis: Long, title: String, body: String): Boolean { armed[id] = atMillis to title; return true }
        override fun cancel(id: Int) { armed.remove(id) }
    }
    private val cairo = ZoneId.of("Africa/Cairo")
    private fun ms(y: Int, m: Int, d: Int, h: Int = 0) = ZonedDateTime.of(y, m, d, h, 0, 0, 0, cairo).toInstant().toEpochMilli()

    @Test fun aMonthAWeekAndTheDayAtTen() {
        val plans = VaultExpiryReminders.plan("جواز السفر", "2027-03-31", ms(2026, 12, 29), listOf(1, 2, 3))
        assertEquals(listOf(ms(2027, 3, 1, 10), ms(2027, 3, 24, 10), ms(2027, 3, 31, 10)), plans.map { it.atMillis })
        assertTrue(plans.all { it.title.contains("جواز السفر") })
    }

    @Test fun momentsAlreadyPastAreSkipped() {
        val plans = VaultExpiryReminders.plan("البطاقة", "2027-01-03", ms(2026, 12, 29), listOf(1, 2, 3))
        assertEquals(1, plans.size)
        assertEquals(ms(2027, 1, 3, 10), plans.single().atMillis)
    }

    @Test fun deleteAndBlankExpiryCancelEverything() {
        val store = Mem(); val n = Fake()
        VaultExpiryReminders.arm(store, n, "doc_a", "الرخصة", "2027-06-01", ms(2026, 12, 29))
        assertEquals(3, n.armed.size)
        VaultExpiryReminders.arm(store, n, "doc_a", "الرخصة", null, ms(2026, 12, 29))
        assertTrue(n.armed.isEmpty())
        VaultExpiryReminders.arm(store, n, "doc_a", "الرخصة", "2027-06-01", ms(2026, 12, 29))
        VaultExpiryReminders.cancel(store, n, "doc_a")
        assertTrue(n.armed.isEmpty())
    }

    @Test fun twoDocumentsNeverShareAnAlarm() {
        val store = Mem(); val n = Fake()
        VaultExpiryReminders.arm(store, n, "doc_a", "الرخصة", "2027-06-01", ms(2026, 12, 29))
        VaultExpiryReminders.arm(store, n, "doc_b", "البطاقة", "2027-07-01", ms(2026, 12, 29))
        assertEquals(6, n.armed.size)
    }

    @Test fun rearmBringsBackOnlyWhatIsAheadAndForgetsThePast() {
        val store = Mem(); val n = Fake()
        VaultExpiryReminders.arm(store, n, "doc_a", "الرخصة", "2027-01-10", ms(2026, 12, 29))
        n.armed.clear()
        VaultExpiryReminders.rearm(store, n, ms(2027, 1, 5))
        assertEquals(1, n.armed.size)
        n.armed.clear()
        VaultExpiryReminders.rearm(store, n, ms(2027, 2, 1))
        assertTrue(n.armed.isEmpty())
        assertFalse(store.m["rfq_vault_expiry_reminders"]!!.contains("doc_a"))
    }

    @Test fun nearestNamesTheClosestDocumentWithinAMonth() {
        val store = Mem(); val n = Fake()
        VaultExpiryReminders.arm(store, n, "doc_a", "الرخصة", "2027-01-20", ms(2026, 12, 29))
        VaultExpiryReminders.arm(store, n, "doc_b", "البطاقة", "2027-01-05", ms(2026, 12, 29))
        VaultExpiryReminders.arm(store, n, "doc_c", "الجواز", "2027-06-01", ms(2026, 12, 29))
        assertEquals("البطاقة" to 6L, VaultExpiryReminders.nearest(store, java.time.LocalDate.of(2026, 12, 30)))
        assertEquals(null, VaultExpiryReminders.nearest(store, java.time.LocalDate.of(2026, 11, 1)))
    }
}
