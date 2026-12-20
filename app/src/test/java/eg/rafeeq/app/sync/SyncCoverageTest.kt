package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What travels and what stays on the phone, key by key.
 *
 * Ahmed's rule (20 Dec 2026): everything the app keeps about a person syncs to their account — «كل حاجة حرفيا
 * تانية» — except the search history and the recent lists, which he named as the one thing that need not.
 * A scheduled alarm is not data about the person either: it belongs to one phone, and a second phone that
 * downloaded it would hold alarms it never set.
 *
 * Every key below rides in one of the seven documents the deployed rules already allow. No new document id:
 * that would need a rules deploy on the owner's account.
 *
 * This test is the rule, not the constants: a key that quietly stops syncing, or a device key that quietly
 * starts, fails here.
 */
class SyncCoverageTest {

    private fun doc(key: String) = SyncPayloads.docIdForKey(key)

    @Test
    fun `the language travels with the settings`() {
        assertEquals(SyncDocs.SETTINGS, doc("rfq_lang"))
    }

    @Test
    fun `the money the budget screen asks for travels with the money`() {
        for (key in listOf("rfq_net_bill", "rfq_mob_bill", "rfq_household_budget_history", "rfq_transit_expense_log", "rfq_trip_logs")) {
            assertEquals(key, SyncDocs.EXPENSES, doc(key))
        }
    }

    @Test
    fun `reading progress and the tasbih travel with worship`() {
        for (key in listOf(
            "rfq_wird_last_read", "rafeeq_last_mushaf_page", "rafeeq_last_mushaf_surah",
            "rafeeq_mushaf_bookmarks", "rfq_tasbeeh_count", "rfq_tasbeeh_target", "rfq_dhikr_counts"
        )) {
            assertEquals(key, SyncDocs.WORSHIP, doc(key))
        }
    }

    @Test
    fun `the papers checklist and the inbox travel in settings, and their alarms do not`() {
        for (key in listOf("rfq_svc_have", "rfq_svc_checklist_case", "rfq_inbox", "rfq_seen_inbox")) {
            assertEquals(key, SyncDocs.SETTINGS, doc(key))
        }
        // The registry of armed reminders holds notification ids for this phone only.
        assertNull(doc("rfq_service_reminders"))
    }

    @Test
    fun `the recent lists stay on the phone by his decision`() {
        assertNull(doc("rfq_recent_services"))
        assertNull(doc("rfq_metro_recent"))
    }

    @Test
    fun `no document outside the deployed rules is written`() {
        // The rules allow exactly these ids under users/{uid}/sync. A group that is not in ALL is a document
        // the app never writes; an id in ALL that the rules refuse is a sync that fails in silence.
        val allowed = setOf("vault", "expenses", "family", "goals", "settings", "homeOrder", "worship", "trips", "chats", "meta")
        for (id in SyncDocs.ALL) assertTrue(id, allowed.contains(id))
    }

    @Test
    fun `the papers checklist goes up and comes back`() {
        val from = MemoryStore(mapOf("rfq_svc_have" to """{"id-card":true}""", "rfq_svc_checklist_case" to """{"passport":"renew"}"""))
        val payload = SyncPayloads.build(SyncDocs.SETTINGS, from, null)!!
        val to = MemoryStore()
        assertTrue(SyncPayloads.apply(SyncDocs.SETTINGS, payload, to, null))
        assertEquals("""{"id-card":true}""", to.get("rfq_svc_have"))
        assertEquals("""{"passport":"renew"}""", to.get("rfq_svc_checklist_case"))
    }

    @Test
    fun `a key from another group may not ride along`() {
        val foreign = """{"keys":{"rfq_prayer_log":"x"}}"""
        assertTrue(!SyncPayloads.apply(SyncDocs.SETTINGS, foreign, MemoryStore(), null))
    }
}
