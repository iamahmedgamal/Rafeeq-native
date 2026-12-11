package eg.rafeeq.app.config

import eg.rafeeq.app.datapacks.DataPacks
import eg.rafeeq.app.datapacks.PackValidators
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteConfigWiringTest {

    @Test fun dashboardEditablePacksAreRegistered() {
        val ids = DataPacks.REGISTRY.map { it.id }.toSet()
        assertTrue("remote-config" in ids)
        assertTrue("bus-data" in ids)
        assertTrue("train-fares" in ids)
        assertTrue("products" in ids)
        // Medical removal: no vaccine pack may come back through the registry.
        assertFalse("vaccines" in ids)
        assertEquals("data/bus-data.json", DataPacks.pack("bus-data")!!.bundledAsset)
        assertEquals("data/products.json", DataPacks.pack("products")!!.bundledAsset)
    }

    @Test fun invalidRemoteConfigRejectedWholeAtInstall() {
        assertFalse(PackValidators.isValid("remote-config", JSONObject("""{"schemaVersion":2}""")))
        assertFalse(PackValidators.isValid(
            "remote-config",
            JSONObject("""{"schemaVersion":1,"points":{"bestAnswer":99999}}"""),
        ))
        assertFalse(PackValidators.isValid(
            "remote-config",
            JSONObject("""{"schemaVersion":1,"sections":{"transit":{"state":"bogus"}}}"""),
        ))
    }

    @Test fun validRemoteConfigPassesInstallGate() {
        assertTrue(PackValidators.isValid(
            "remote-config",
            JSONObject("""{"schemaVersion":1,"sections":{"transit":{"enabled":false}},
                           "points":{"transitLine":10},"catalog":[]}"""),
        ))
    }

    @Test fun unvalidatedPacksKeepHashSizeJsonGateOnly() {
        assertTrue(PackValidators.isValid("bus-data", JSONObject("""{"anything":true}""")))
    }

    @Test fun storeStartsAtBundledFloor() {
        assertEquals(RemoteConfig.BUNDLED, RemoteConfigStore.current())
        assertTrue(RemoteConfigStore.current().disabledIds().isEmpty())
    }
}
