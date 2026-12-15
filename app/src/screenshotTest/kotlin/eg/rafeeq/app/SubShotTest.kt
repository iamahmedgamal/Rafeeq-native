package eg.rafeeq.app
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.pro.*
import eg.rafeeq.app.pro.ui.SubscriptionCard
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** Sample data lives here only. Prices are test strings, not real store prices. */
class SubShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 4600))
    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("sub_$name") { RafeeqTheme { androidx.compose.material3.Surface { Column(Modifier.padding(10.dp).verticalScroll(rememberScrollState())) { c() } } } }
        paparazzi.snapshot("sub_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { androidx.compose.material3.Surface { Column(Modifier.padding(10.dp).verticalScroll(rememberScrollState())) { c() } } } }
    }
    private val fake = object : PlayBilling {
        override suspend fun loadPlans() = listOf(PlayPlan("monthly", "m", "EGP 39.99 (test)"), PlayPlan("quarterly", "q", "EGP 99.99 (test)"), PlayPlan("yearly", "y", "EGP 339.99 (test)"))
        override suspend fun buy(plan: PlayPlan): String? = null
        override suspend fun restore(): String? = null
    }
    private val fake0 = listOf(PlayPlan("monthly", "m", "EGP 39.99 (test)"), PlayPlan("quarterly", "q", "EGP 99.99 (test)"), PlayPlan("yearly", "y", "EGP 339.99 (test)"))
    private val free = SubscriptionStatus(false, "free", 0, false, null, null, "الباقة المجانية")
    private val pro = SubscriptionStatus(true, "pro", 12, false, "2026-11-01T10:00:00.000Z", "2026-12-17T10:00:00.000Z", "رفيق Pro شهري")
    @Test fun freeCollapsed() = both("free_collapsed") { SubscriptionCard(free, false, false) }
    @Test fun loadingCollapsed() = both("loading") { SubscriptionCard(null, true, false) }
    @Test fun expired() = both("expired") { SubscriptionCard(free.copy(tier = "expired"), false, false) }
    /** The state a person in it actually needs to act on: expanded, with the plans and the way to renew. */
    @Test fun expiredOpen() = both("expired_open") { SubscriptionCard(free.copy(tier = "expired"), false, false, startExpanded = true, billing = fake, initialPlans = fake0) }
    @Test fun proCollapsed() = both("pro_collapsed") { SubscriptionCard(pro, false, false) }
    @Test fun freeOpen() = both("free_open") { SubscriptionCard(free, false, false, startExpanded = true, billing = fake, initialPlans = fake0, initialMsg = "err" to "الكود غير صحيح (نص تجريبي)") }
    @Test fun proOpen() = both("pro_open") { SubscriptionCard(pro.copy(isExpiringSoon = true, daysRemaining = 3), false, true, startExpanded = true) }
}
