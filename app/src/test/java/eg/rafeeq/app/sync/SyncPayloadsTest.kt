package eg.rafeeq.app.sync

import eg.rafeeq.app.assistant.AssistantChat
import eg.rafeeq.app.profile.AdhanSounds
import eg.rafeeq.app.profile.NotifPrefsStore
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.worship.ui.WorshipCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What travels, and what stays on the device. The groups are the ones a person would be surprised to lose:
 * their notification settings, their prayer log and khatma progress, the trips they saved, and the assistant
 * conversations the sheet tells them are saved in their account. The alarm times are not here on purpose: an
 * alarm is the device's own appointment.
 */
class SyncPayloadsTest {

    private fun store(vararg pairs: Pair<String, String>) = MemoryStore(pairs.toMap())

    @Test
    fun theNewGroupsAreOnesTheAppWritesTo() {
        assertEquals(SyncDocs.SETTINGS, SyncPayloads.docIdForKey(NotifPrefsStore.KEY))
        assertEquals(SyncDocs.SETTINGS, SyncPayloads.docIdForKey(AdhanSounds.ADHAN_CHOICE_KEY))
        assertEquals(SyncDocs.WORSHIP, SyncPayloads.docIdForKey(WorshipCache.PRAYER_LOG_KEY))
        assertEquals(SyncDocs.WORSHIP, SyncPayloads.docIdForKey(WorshipCache.KHATMA_DONE_KEY))
        assertEquals(SyncDocs.TRIPS, SyncPayloads.docIdForKey("rfq_metro_saved"))
        assertEquals(SyncDocs.CHATS, SyncPayloads.docIdForKey(AssistantChat.STORE_KEY))
    }

    @Test
    fun aScheduledAlarmStaysOnTheDevice() {
        // The khatma reminder time is an alarm, not progress: it must not travel and must not be pulled down.
        assertNull(SyncPayloads.docIdForKey(WorshipCache.KHATMA_REMIND_KEY))
    }

    @Test
    fun thePrayerLogGoesUpAndComesBack() {
        val log = """{"2026-12-11":{"fajr":true,"dhuhr":true},"2026-12-12":{"fajr":true}}"""
        val s = store(WorshipCache.PRAYER_LOG_KEY to log)
        val payload = SyncPayloads.build(SyncDocs.WORSHIP, s, null)
        assertNotNull(payload)

        val other = MemoryStore()
        assertTrue(SyncPayloads.apply(SyncDocs.WORSHIP, payload!!, other, null))
        assertEquals(log, other.get(WorshipCache.PRAYER_LOG_KEY))
    }

    @Test
    fun theSavedTripsGoUpAndComeBack() {
        val trips = """[{"from":"الجيزة","to":"رمسيس"}]"""
        val s = store("rfq_metro_saved" to trips)
        val payload = SyncPayloads.build(SyncDocs.TRIPS, s, null)!!
        val other = MemoryStore()
        assertTrue(SyncPayloads.apply(SyncDocs.TRIPS, payload, other, null))
        assertEquals(trips, other.get("rfq_metro_saved"))
    }

    @Test
    fun theChatsAreTrimmedToTheNewestFifteenInBothDirections() {
        val rows = (1..20).joinToString(",") { i ->
            """{"id":"c$i","title":"محادثة $i","updatedAt":$i,"messages":[]}"""
        }
        val s = store(AssistantChat.STORE_KEY to "[$rows]")
        val payload = SyncPayloads.build(SyncDocs.CHATS, s, null)!!
        val other = MemoryStore()
        assertTrue(SyncPayloads.apply(SyncDocs.CHATS, payload, other, null))

        val saved = other.get(AssistantChat.STORE_KEY)!!
        val ids = Regex(""""id":"(c\d+)"""").findAll(saved).map { it.groupValues[1] }.toList()
        assertEquals(AssistantChat.MAX_LOCAL_CHATS, ids.size)
        assertEquals((20 downTo 6).map { "c$it" }, ids)
    }

    @Test
    fun aTombstoneDeletesTheLocalKey() {
        val s = store("theme" to "classic", "rfq_app_theme" to "royal")
        val payload = "{\"keys\":{\"theme\":\"dark\"},\"deletedKeys\":{\"rfq_app_theme\":400}}"
        assertTrue(SyncPayloads.apply(SyncDocs.SETTINGS, payload, s, null))
        assertEquals("dark", s.get("theme"))
        assertNull(s.get("rfq_app_theme"))
    }

    @Test
    fun aChatsPayloadThatIsNotAListIsRefused() {
        assertFalse(SyncPayloads.apply(SyncDocs.CHATS, "{\"keys\":{}}", MemoryStore(), null))
    }

    @Test
    fun theNotificationSettingsTravelWithTheTheme() {
        val s = store(NotifPrefsStore.KEY to """{"prayers":{"fajr":"adhan"}}""", "theme" to "classic")
        val payload = SyncPayloads.build(SyncDocs.SETTINGS, s, null)!!
        val other = MemoryStore()
        assertTrue(SyncPayloads.apply(SyncDocs.SETTINGS, payload, other, null))
        assertEquals("""{"prayers":{"fajr":"adhan"}}""", other.get(NotifPrefsStore.KEY))
        assertEquals("classic", other.get("theme"))
    }
}
