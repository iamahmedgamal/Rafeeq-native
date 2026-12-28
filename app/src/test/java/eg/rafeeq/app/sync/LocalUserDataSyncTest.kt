package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The eighteen keys that used to live on one phone only (main, 28 Dec 2026). Each one is something a person set or
 * wrote, so each one has to travel in the settings document, and a phone that already holds them must keep them when
 * an older document lands.
 */
class LocalUserDataSyncTest {

    private val keys = listOf(
        "rfq_asr_school",
        "rafeeq_high_latitude_rule",
        "rafeeq_prayer_country",
        "rafeeq_prayer_country_city",
        "rafeeq_prayer_city",
        "rafeeq_prayer_city_mode",
        "rafeeq_reciter",
        "rafeeq_tafsir_ed",
        "rfq_mp3quran_recitation",
        "rfq_khatmah_remind",
        "rfq_train_saved_routes_v1",
        "rfq_train_followed_route_v1",
        "rfq_vault_recovery_question",
        "rafeeq_support_tickets",
        "rfq_welcome_seen",
        "tour_done",
        "rfq_perms_done",
        "rfq_home_order_hint_seen",
    )

    @Test fun everyOneBelongsToTheSettingsDocument() {
        for (key in keys) assertEquals(key, SyncDocs.SETTINGS, SyncPayloads.docIdForKey(key))
    }

    @Test fun thePayloadCarriesThemAll() {
        val store = MemoryStore(keys.associateWith { "v-$it" })
        val payload = SyncPayloads.build(SyncDocs.SETTINGS, store, null)!!
        for (key in keys) assertTrue("missing $key", payload.contains(key))
    }

    @Test fun aNewPhoneReceivesThem() {
        val payload = "{\"keys\":{" + keys.joinToString(",") { "\"$it\":\"from-account\"" } + "}}"
        val store = MemoryStore()
        assertTrue(SyncPayloads.apply(SyncDocs.SETTINGS, payload, store, null))
        for (key in keys) assertEquals("from-account", store.get(key))
    }

    @Test fun aDocumentThatNeverHeardOfThemCannotDeleteThem() {
        val store = MemoryStore(keys.associateWith { "local-$it" } + ("rfq_lang" to "ar"))
        assertTrue(SyncPayloads.apply(SyncDocs.SETTINGS, "{\"keys\":{\"rfq_lang\":\"en\"}}", store, null))
        for (key in keys) assertEquals("local-$key", store.get(key))
        assertEquals("en", store.get("rfq_lang"))
    }
}
