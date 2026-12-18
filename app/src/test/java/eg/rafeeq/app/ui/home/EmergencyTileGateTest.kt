package eg.rafeeq.app.ui.home

import eg.rafeeq.app.config.RemoteConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The old emergency card (a medical record) left the app on 12 Dec 2026 and stays gone.
 * «الطوارئ» returned 17 Dec 2026 as a hotlines screen only (EmergencyLane) with an
 * always-visible home tile. The family section is removed from both builds.
 */
class EmergencyTileGateTest {
    @Test fun theEmergencyTileIsAlwaysOnHome() {
        assertTrue("emergency" in HomeModel.groups(health = false).flatMap { it.cards }.map { it.id })
        assertTrue("emergency" in HomeModel.groups(health = true).flatMap { it.cards }.map { it.id })
        // Even a config that tries to disable it cannot hide it.
        assertTrue("emergency" in HomeModel.groups(true, null, emptyMap(), setOf("emergency"), null)
            .flatMap { it.cards }.map { it.id })
        // And a saved order that never named it still gets the tile.
        assertTrue("emergency" in HomeModel.groups(true, null, emptyMap(), emptySet(), listOf("schools"))
            .flatMap { it.cards }.map { it.id })
    }

    @Test fun theFamilyTileIsInNoBuild() {
        assertFalse("family" in HomeModel.groups(health = false).flatMap { it.cards }.map { it.id })
        assertFalse("family" in HomeModel.groups(health = true).flatMap { it.cards }.map { it.id })
    }

    @Test fun theRemoteGateKeepsFamilyAbsent() {
        assertFalse(RemoteConfig.BUNDLED.isEnabled("family", healthFeatures = false))
        assertFalse(RemoteConfig.BUNDLED.isEnabled("family", healthFeatures = true))
    }
}
