package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.ui.kit.EmptyState
import eg.rafeeq.app.ui.kit.ErrorState
import eg.rafeeq.app.ui.kit.LoadingState
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** The three state views at 393dp, light and dark, against StateViews.jsx. */
class StateViewsReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private fun shot(name: String, dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) =
        paparazzi.snapshot(name) {
            RafeeqTheme(theme = "classic", forceDark = dark) { Surface(Modifier.fillMaxSize()) { content() } }
        }

    @Test fun loading() = shot("state_loading", false) { LoadingState() }
    @Test fun loadingDark() = shot("state_loading_dark", true) { LoadingState() }
    @Test fun empty() = shot("state_empty", false) {
        EmptyState("لا توجد بيانات حالياً", "لسه مفيش حاجة هنا. أول ما يبقى فيه، هتلاقيها في الصفحة دي.")
    }
    @Test fun emptyWithAction() = shot("state_empty_action", false) {
        EmptyState("مفيش مشاوير محفوظة", "ضيف مصلحة لمشاويرك وهتلاقيها هنا.", action = { RfButton("ضيف مصلحة", {}) })
    }
    @Test fun error() = shot("state_error", false) {
        ErrorState("تعذر إتمام الطلب", onRetry = {}, description = "حاول تاني بعد شوية، أو اتأكد من اتصالك بالنت.")
    }
    @Test fun errorDark() = shot("state_error_dark", true) {
        ErrorState("تعذر إتمام الطلب", onRetry = {}, description = "حاول تاني بعد شوية، أو اتأكد من اتصالك بالنت.")
    }
}
