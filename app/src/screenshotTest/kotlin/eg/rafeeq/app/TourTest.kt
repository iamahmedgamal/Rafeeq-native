package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.tutorial.TourData
import eg.rafeeq.app.tutorial.TourPanel
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TourTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1600))

    @Test fun doneFlagUsesTheLegacyKey() {
        val store = MemoryStore()
        assertFalse(TourData.done(store))
        TourData.markDone(store)
        assertEquals("1", store.get("tour_done"))
        assertTrue(TourData.done(store))
    }

    @Test fun fiveStepsWithCopy() {
        assertEquals(5, TourData.STEPS.size)
        TourData.STEPS.forEach { assertTrue(it.title.isNotBlank()); assertTrue(it.desc.isNotBlank()) }
        assertEquals("خلص ورقك ومشاويرك", TourData.STEPS.first().title)
        assertEquals("خصّص شكل تطبيقك", TourData.STEPS.last().title)
    }

    @Test fun firstStep() {
        paparazzi.snapshot("tour_1") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) { TourPanel(0, {}, {}) } } } }
    }

    @Test fun middleStepDark() {
        paparazzi.snapshot("tour_3_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) { TourPanel(2, {}, {}) } } } }
    }

    @Test fun lastStep() {
        paparazzi.snapshot("tour_5") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) { TourPanel(4, {}, {}) } } } }
    }
}
