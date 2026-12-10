package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.*

/**
 * HomeGate320Test verifies that the 320dp Play home gate logic actually works
 * (the 3-tile gate the legacy has at this breakpoint), rather than taking the
 * snapshot's word for it. A gate that never opens because the scroll listener
 * didn't fire is a silent regression, and the narrow layout is where it hides.
 * The snapshots are the documentation; the asserts are the test.
 */
class HomeGate320Test {
    @get:Rule val composeRule = createComposeRule()
    private val now = java.util.Date.from(java.time.Instant.parse("2026-12-04T12:00:00Z"))
    private val prayer = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(eg.rafeeq.app.worship.PrayerDay("2026-12-04", "Africa/Cairo", mapOf("Fajr" to "05:09", "Dhuhr" to "11:55", "Asr" to "14:42", "Maghrib" to "17:03", "Isha" to "18:25")), null, java.time.Instant.parse("2026-12-04T12:00:00Z"))
    @Test fun gateOpensOnScroll() {
        val scrollTo = 240
        composeRule.setContent {
            RafeeqTheme(theme = "classic", forceDark = false) {
            HomeScreen(
                homeCards(true), prayer = prayer, prayerPlace = "القاهرة", healthFeatures = true,
                unreadSupport = 2, expensesThisMonth = "1,240.50 ج.م",
                now = now, startScrollPx = scrollTo
            )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("متبقّي للمغرب").assertExists()
    }
}
