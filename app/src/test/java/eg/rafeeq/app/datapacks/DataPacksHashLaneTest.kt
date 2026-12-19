package eg.rafeeq.app.datapacks

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The data-pack lane (19 Dec): bus lines, train fares, services, products and the rest may be published by hash
 * like the document packs, but in their own pointer file. Two invariants decide whether that is safe:
 *
 * 1. the hash lane and the int-version lane never share a pack, so no hash pointer can shadow the pointer a
 *    bundled loader reads (that is why these packs were excluded in the first place);
 * 2. a publish is installed only in the shape the app already reads — the flat rows[] document the API carries
 *    for transitData is refused, never mapped by guesswork into fields it does not have.
 */
class DataPacksHashLaneTest {

    @Test fun theTwoLanesAreDisjointAndEveryDataPackIsRegistered() {
        assertTrue(DataPacks.HASH_DATA_PACK_IDS.intersect(DataPacks.DOCUMENT_PACK_IDS).isEmpty())
        for (id in DataPacks.HASH_DATA_PACK_IDS) {
            val pack = DataPacks.pack(id)
            assertTrue("$id must be registered", pack != null)
            assertTrue("$id must keep a bundled floor", pack!!.bundledAsset != null)
        }
    }

    @Test fun aFlatRowsPublishIsRefused() {
        // Exactly the document the API serves for transitData today: right name, wrong shape.
        val flat = JSONObject("""{"schemaVersion":1,"class":"transitData","version":"149b6c913e7a309b1e3634bac04effd5","rows":[{"id":"cairo_collective_129","type":"bus","no":"نقل جماعي 129"}]}""")
        assertFalse("a rows[] document must not install as bus-data", DataPacks.dataPackShapeOk("bus-data", flat))
        assertFalse("nor as services", DataPacks.dataPackShapeOk("services", flat))
    }

    @Test fun aPublishInTheBundledShapePasses() {
        // The real bundled files, read as the publisher would send them.
        val root = listOf("src/main/assets/data", "app/src/main/assets/data")
            .map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no assets dir from ${File("").absolutePath}")
        val bus = JSONObject(File(root, "bus-data.json").readText())
        val services = JSONObject(File(root, "services.json").readText())
        assertTrue(DataPacks.dataPackShapeOk("bus-data", bus))
        assertTrue(DataPacks.dataPackShapeOk("services", services))
        assertEquals("bus-data needs the cta_lines key the loader reads", true, bus.has("cta_lines"))
    }

    @Test fun aThinnerPublishThanTheBundledFileIsRefused() {
        // The real cloud copy today: one correction row. The bundled bus file carries 149 CTA lines.
        val root = listOf("src/main/assets/data", "app/src/main/assets/data")
            .map { File(it) }.firstOrNull { it.isDirectory }!!
        val bundledBus = JSONObject(File(root, "bus-data.json").readText())
        val bundledRows = DataPacks.dataPackRowCount("bus-data", bundledBus)
        assertTrue("bundled bus data must have rows", bundledRows > 0)
        val thin = JSONObject("""{"schemaVersion":1,"class":"transitData","version":"149b6c913e7a309b1e3634bac04effd5","cta_lines":[{"line":"2","fare_egp":25}]}""")
        assertTrue("shape passes — the array is there", DataPacks.dataPackShapeOk("bus-data", thin))
        assertTrue("but it is thinner than the bundled file", DataPacks.dataPackRowCount("bus-data", thin) < bundledRows)
    }

    @Test fun aMissingRowsArrayCountsAsMinusOne() {
        assertEquals(-1, DataPacks.dataPackRowCount("bus-data", JSONObject("""{"rows":[]}""")))
        assertEquals(-1, DataPacks.dataPackRowCount("unknown-pack", JSONObject("""{"rows":[]}""")))
    }

    @Test fun anUnknownHashIsNeverAnInstall() {
        assertFalse(DataPacks.isDocumentHash(""))
        assertFalse(DataPacks.isDocumentHash("bus-data")) // an id is not a hash
    }
}
