package eg.rafeeq.app.sync

import eg.rafeeq.app.product.SavingsGoalStore
import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The savings goal is the person's, not the phone's (main, 28 Dec 2026): it has to travel in the settings document,
 * and an account whose document predates it must not cost anyone the goal already on their phone.
 */
class SavingsGoalSyncTest {

    @Test fun theGoalBelongsToTheSettingsDocument() {
        assertEquals(SyncDocs.SETTINGS, SyncPayloads.docIdForKey(SavingsGoalStore.KEY))
    }

    @Test fun thePayloadCarriesTheGoal() {
        val store = MemoryStore(mapOf(SavingsGoalStore.KEY to "12000.0;500.5;1000.0;1700000000000"))
        val payload = SyncPayloads.build(SyncDocs.SETTINGS, store, null)!!
        assertTrue(payload, payload.contains(SavingsGoalStore.KEY))
        assertTrue(payload, payload.contains("12000.0;500.5;1000.0;1700000000000"))
    }

    @Test fun aGoalOnThisPhoneSurvivesADocumentThatNeverHeardOfIt() {
        val store = MemoryStore(mapOf(SavingsGoalStore.KEY to "9000.0;100.0;300.0;0", "rfq_lang" to "ar"))
        val older = "{\"keys\":{\"rfq_lang\":\"en\"}}"
        assertTrue(SyncPayloads.apply(SyncDocs.SETTINGS, older, store, null))
        assertEquals("9000.0;100.0;300.0;0", store.get(SavingsGoalStore.KEY))
        assertEquals("en", store.get("rfq_lang"))
    }

    @Test fun aGoalFromTheAccountLandsOnANewPhone() {
        val store = MemoryStore()
        val payload = "{\"keys\":{\"rfq_savings_goal_v1\":\"20000.0;0.0;500.0;1700000000000\"}}"
        assertTrue(SyncPayloads.apply(SyncDocs.SETTINGS, payload, store, null))
        assertEquals(SavingsGoalStore.Goal(20000.0, 0.0, 500.0, 1_700_000_000_000L), SavingsGoalStore.read(store))
    }
}
