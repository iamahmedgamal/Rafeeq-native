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

    @Test fun documentPacksAreExactlyTheTwoUnbundledOnes() {
        assertEquals(setOf("prayerCard", "cardTemplates"), DataPacks.DOCUMENT_PACK_IDS)
        for (id in DataPacks.DOCUMENT_PACK_IDS) {
            val pack = DataPacks.pack(id)
            assertTrue("$id must be registered", pack != null)
            // No bundled asset: the floor is code (Azhar / bundled deck), so a
            // hash pointer here can never shadow bundled data.
            assertEquals(null, pack!!.bundledAsset)
        }
        // Bundled packs stay on the int-version scheme.
        for (id in listOf("services", "offices", "schools", "bus-data", "train-fares", "products")) {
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
