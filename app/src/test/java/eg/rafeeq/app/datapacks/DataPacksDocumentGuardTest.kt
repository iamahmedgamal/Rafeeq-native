package eg.rafeeq.app.datapacks

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Third focused review of the document-pack lane (17 Dec): the live API may
 * install prayerCard/cardTemplates only, under a server-shaped hash, and no
 * hash pointer may ever land on a bundled int-version pack.
 */
class DataPacksDocumentGuardTest {

    @Test fun documentPacksAreTheOnesTheDashboardPublishes() {
        // SPEC CHANGED, 19 Dec, by a written decision (main) — this is a decision, not a correction: services,
        // transitData and officesData are bundled in the APK AND published as documents. That is deliberate. Their
        // loaders read the installed document first and fall back to the bundled copy, so a publish is an update
        // rather than a replacement with nothing behind it, and the int-version pointer is simply no longer used for
        // them. The set is the packs the live manifest actually
        // publishes — prayerCard, cardTemplates, services, transitData — checked against
        // /api/account?action=pack_manifest on 19 Dec. profileAssets and customAvatars left the set because the
        // dashboard never publishes them: the app was waiting for two publishes that never come while dropping the
        // two that do, so every services and transitData update since 12 December was fetched, verified and thrown
        // away. The rule this test exists for is unchanged: a document pack must be registered, and its loader must
        // read the installed document with a real floor under it.
        assertEquals(
            // 21 December, Ahmed's own request: «لو المنتجات اتعدلت من الداشبورد تبقى تتعدل على الأبليكيشن…
            // نعدّل من الداشبورد وما نعطّلش اللانش». productVerdicts carries verdicts only, keyed by gtin, and its
            // floor is the merged catalogue the APK already ships — the 2 MB catalogue itself stays an asset.
            setOf("prayerCard", "cardTemplates", "services", "transitData", "officesData", "appContent", "productVerdicts"),
            DataPacks.DOCUMENT_PACK_IDS,
        )
        for (id in DataPacks.DOCUMENT_PACK_IDS) {
            val pack = DataPacks.pack(id)
            assertTrue("$id must be registered", pack != null)
        }
        // Packs that ship no bundled copy keep code as their floor; the two data packs fall back to the asset the
        // APK carries, which is what makes a publish an update rather than a replacement with nothing behind it.
        for (id in listOf("prayerCard", "cardTemplates", "appContent", "productVerdicts")) {
            assertEquals("$id ships no bundled copy", null, DataPacks.pack(id)!!.bundledAsset)
        }
        for (id in listOf("services", "transitData", "officesData")) {
            assertTrue("$id is published by the dashboard", id in DataPacks.DOCUMENT_PACK_IDS)
        }
        // Bundled packs that are not published as documents stay on the int-version scheme.
        for (id in listOf("offices", "schools", "bus-data", "products")) {
            assertFalse("$id must not be a document pack", id in DataPacks.DOCUMENT_PACK_IDS)
            assertTrue(DataPacks.pack(id)!!.bundledAsset != null)
        }
    }

    @Test fun hashGuardMatchesServerContract() {
        assertTrue(DataPacks.isDocumentHash("a1322383bead65ba20e1836c758fac75"))
        assertTrue(DataPacks.isDocumentHash("0123456789abcdef")) // all-digit/hex chance stays valid
        assertFalse(DataPacks.isDocumentHash(""))
        assertFalse(DataPacks.isDocumentHash("abc123")) // too short
        assertFalse(DataPacks.isDocumentHash("../prayerCard")) // never a path
        assertFalse(DataPacks.isDocumentHash("a1322383bead65ba20e1836c758fac7g")) // non-hex
        assertFalse(DataPacks.isDocumentHash("A1322383BEAD65BA20E1836C758FAC75")) // server lowercases
        assertFalse(DataPacks.isDocumentHash("a1322383&action=pack_manifest")) // never URL syntax
    }

    @Test fun envelopeMustNameThePackAndHashBeingInstalled() {
        val hash = "a1322383bead65ba20e1836c758fac75"
        val good = JSONObject(
            """{"schemaVersion":1,"class":"prayerCard","version":"$hash","document":{"schemaVersion":1}}"""
        )
        assertTrue(DataPacks.documentEnvelopeOk("prayerCard", hash, good))
        val wrongClass = JSONObject(
            """{"schemaVersion":1,"class":"cardTemplates","version":"$hash","document":{"schemaVersion":1}}"""
        )
        assertFalse(DataPacks.documentEnvelopeOk("prayerCard", hash, wrongClass))
        val wrongVersion = JSONObject(
            """{"schemaVersion":1,"class":"prayerCard","version":"b1322383bead65ba20e1836c758fac75","document":{"schemaVersion":1}}"""
        )
        assertFalse(DataPacks.documentEnvelopeOk("prayerCard", hash, wrongVersion))
        val missingFields = JSONObject("""{"document":{"schemaVersion":1}}""")
        assertFalse(DataPacks.documentEnvelopeOk("prayerCard", hash, missingFields))
        // Bare document: content validator still gates it, envelope is absent.
        assertTrue(DataPacks.documentEnvelopeOk("prayerCard", hash, JSONObject("""{"schemaVersion":1}""")))
    }
}
