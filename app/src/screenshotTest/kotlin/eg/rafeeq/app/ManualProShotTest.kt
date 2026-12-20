package eg.rafeeq.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.pro.ManualPayRoute
import eg.rafeeq.app.pro.ManualPlan
import eg.rafeeq.app.pro.ManualProConfig
import eg.rafeeq.app.pro.ui.ManualProScreen
import eg.rafeeq.app.pro.ui.ProRequest
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The manual Pro screen with a full published config — three plans, both payment routes, a note — because a shot of
 * the empty state proves nothing about the layout Muse called out.
 *
 * The state that matters is the one a member sees: a plan selected, a route selected with its link row under it, and
 * the upload row before and after an image. `WithActivityResults` supplies the picker's registry (Paparazzi has no
 * Activity, so the real picker would throw before drawing a pixel).
 */
class ManualProShotTest {

    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2100))

    private val config = ManualProConfig(
        plans = eg.rafeeq.app.pro.ManualPro.defaults().plans,
        routes = listOf(
            ManualPayRoute("instapay", "إنستاباي", "https://example.test/instapay"),
            ManualPayRoute("paypal", "PayPal", "https://example.test/paypal"),
        ),
        note = "التحويل على نفس الرقم المسجّل في الحساب.",
    )

    private fun request(sent: Boolean = false, result: String = "", paypal: Boolean = false) = ProRequest(
        config = if (paypal) config.copy(routes = config.routes.reversed()) else config,
        busy = false,
        result = result,
        sent = sent,
        load = {},
        openUrl = {},
        submit = { _, _, _ -> },
    )

    private fun shot(name: String, shift: Int = 0, sent: Boolean = false, paypal: Boolean = false) {
        val content: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                Box(Modifier.fillMaxSize().offset(y = (-shift).dp)) {
                    ManualProScreen(request(sent = sent, paypal = paypal), onBack = {})
                }
            }
        }
        paparazzi.snapshot("${name}_light") {
            RafeeqTheme { WithActivityResults { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { content() } } }
        }
        paparazzi.snapshot("${name}_dark") {
            RafeeqTheme(theme = "classic", forceDark = true) {
                WithActivityResults { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { content() } }
            }
        }
    }

    @Test fun paypalTop() = shot("paypal462", paypal = true)
    @Test fun manualTop() = shot("pro_manual_top")
    @Test fun manualPlans() = shot("pro_manual_plans", 380)
    @Test fun manualRoutes() = shot("pro_manual_routes", 760)
    @Test fun manualUploadAndSend() = shot("pro_manual_send", 1140)
    @Test fun manualSent() = shot("pro_manual_sent", 0, sent = true)
}
