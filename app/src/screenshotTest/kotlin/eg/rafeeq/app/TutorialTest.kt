package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.tutorial.TutorialData
import eg.rafeeq.app.tutorial.TutorialPanel
import eg.rafeeq.app.tutorial.TutorialState
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TutorialTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1400))

    @Test fun seenStateUsesTheLegacyKey() {
        val store = MemoryStore()
        assertFalse(TutorialState.seen(store, "vault"))
        TutorialState.markSeen(store, "vault")
        assertEquals("1", store.get("rfq_tut_vault"))
        assertTrue(TutorialState.seen(store, "vault"))
        assertFalse("other tabs stay unseen", TutorialState.seen(store, "cards"))
    }

    @Test fun everyTabHasCopy() {
        // legacy order (SectionTutorial.jsx), with family between transit and worship as the full build has it
        val tabs = listOf("expenses", "cards", "products", "services", "transit", "family", "worship", "community", "abroad", "schools", "vault", "bills", "goals", "emergency")
        assertEquals(tabs, TutorialData.ALL.keys.toList())
        TutorialData.ALL.values.forEach { t ->
            assertTrue("${t.tab} title", t.title.isNotBlank())
            assertTrue("${t.tab} subtitle", t.subtitle.isNotBlank())
            assertTrue("${t.tab} steps", t.steps.isNotEmpty())
        }
    }

    @Test fun noGuidePromisesAnAdhan() {
        TutorialData.ALL.values.forEach { t ->
            (listOf(t.title, t.subtitle, t.about) + t.steps).forEach { line ->
                assertFalse("adhan in ${t.tab}: $line", line.contains("أذان"))
            }
        }
    }

    @Test fun theFamilyGuideExistsInTheFullBuildOnly() {
        assertTrue(TutorialData.get("family", healthFeatures = true) != null)
        assertTrue(TutorialData.get("family", healthFeatures = false) == null)
    }

    @Test fun theVaultGuideUsesTheWordingOurBuildRenders() {
        // legacy picks «بعد انتهاء Pro» when HEALTH_FEATURES is on, which is this build
        assertTrue(TutorialData.ALL.getValue("vault").steps[1].contains("بعد انتهاء Pro"))
    }

    @Test fun theWorshipGuideNamesThePrayerAlert() {
        assertTrue(TutorialData.ALL.getValue("worship").steps[1].contains("تنبيه الصلاة"))
    }

    @Test fun vaultPanel() {
        val t = TutorialData.ALL.getValue("vault")
        paparazzi.snapshot("tut_vault") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { TutorialPanel(t, {}) } } }
        paparazzi.snapshot("tut_vault_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { TutorialPanel(t, {}) } } }
    }

    @Test fun servicesPanel() {
        val t = TutorialData.ALL.getValue("services")
        paparazzi.snapshot("tut_services") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { TutorialPanel(t, {}) } } }
    }
}
