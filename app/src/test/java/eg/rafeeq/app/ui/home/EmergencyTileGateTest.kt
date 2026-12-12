package eg.rafeeq.app.ui.home

import eg.rafeeq.app.config.RemoteConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The emergency tile and the emergency card left the app on 12 Dec 2026: the card was a medical record, and
 * the tile opened a lane that rendered nothing else. The family tile stays, and it is offered in every build.
 */
class EmergencyTileGateTest {
    @Test fun theEmergencyTileIsInNoBuild() {
        assertFalse("emergency" in HomeModel.groups(health = false).flatMap { it.cards }.map { it.id })
        assertFalse("emergency" in HomeModel.groups(health = true).flatMap { it.cards }.map { it.id })
    }

    @Test fun theFamilyTileIsInEveryBuild() {
        assertTrue("family" in HomeModel.groups(health = false).flatMap { it.cards }.map { it.id })
        assertTrue("family" in HomeModel.groups(health = true).flatMap { it.cards }.map { it.id })
    }

    @Test fun theRemoteGateNoLongerSwitchesFamilyOff() {
        assertTrue(RemoteConfig.BUNDLED.isEnabled("family", healthFeatures = false))
        assertTrue(RemoteConfig.BUNDLED.isEnabled("family", healthFeatures = true))
    }
}
