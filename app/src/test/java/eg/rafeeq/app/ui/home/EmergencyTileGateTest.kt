package eg.rafeeq.app.ui.home

import eg.rafeeq.app.config.RemoteConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Emergency is a tab of the family/health section: gated on the same health flag everywhere. */
class EmergencyTileGateTest {
    @Test fun emergencyTileAbsentWithoutHealth() {
        val ids = HomeModel.groups(health = false).flatMap { it.cards }.map { it.id }
        assertFalse("emergency" in ids)
        assertFalse("family" in ids)
    }

    @Test fun emergencyTilePresentWithHealth() {
        val ids = HomeModel.groups(health = true).flatMap { it.cards }.map { it.id }
        assertTrue("emergency" in ids)
        assertTrue("family" in ids)
    }

    @Test fun remoteGateMatchesTileGate() {
        assertFalse(RemoteConfig.BUNDLED.isEnabled("emergency", healthFeatures = false))
        assertTrue(RemoteConfig.BUNDLED.isEnabled("emergency", healthFeatures = true))
    }
}
