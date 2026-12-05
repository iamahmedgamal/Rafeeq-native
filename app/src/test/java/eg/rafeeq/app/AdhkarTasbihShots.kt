package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.worship.ui.AdhkarScreen
import eg.rafeeq.app.worship.ui.TasbihScreen
import org.junit.Rule
import org.junit.Test

/**
 * The two worship states that a user reaches by tapping, so they had never been photographed: the adhkar
 * category row with every category open, and the tasbih target picker. Both are framed at 960x1000 at XXHIGH
 * so they are a real 3x and not a downsized thumbnail, and each runs light and dark because the app ships both.
 */
class AdhkarTasbihShots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 1000, density = Density.XXHIGH)
    )

    private fun shot(name: String, dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
        paparazzi.snapshot(name) {
            if (dark) RafeeqTheme(theme = "classic", forceDark = true) { content() } else RafeeqTheme { content() }
        }
    }

    @Test fun adhkarCategoriesOpenLight() = shot("adhkar_categories_open_light", dark = false) {
        // AdhkarScreen scrolls itself, so wrapping it in another verticalScroll measures a scrollable inside
        // infinite height and throws. The surface alone is the host.
        Surface(Modifier.fillMaxSize()) {
            AdhkarScreen(AppServices(store = MemoryStore()), initialAllCategories = true)
        }
    }

    @Test fun adhkarCategoriesOpenDark() = shot("adhkar_categories_open_dark", dark = true) {
        // AdhkarScreen scrolls itself, so wrapping it in another verticalScroll measures a scrollable inside
        // infinite height and throws. The surface alone is the host.
        Surface(Modifier.fillMaxSize()) {
            AdhkarScreen(AppServices(store = MemoryStore()), initialAllCategories = true)
        }
    }

    @Test fun tasbihTargetPickerLight() = shot("tasbih_target_picker_light", dark = false) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                TasbihScreen(AppServices(store = MemoryStore()), initialTargetOpen = true)
            }
        }
    }

    @Test fun tasbihTargetPickerDark() = shot("tasbih_target_picker_dark", dark = true) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                TasbihScreen(AppServices(store = MemoryStore()), initialTargetOpen = true)
            }
        }
    }
}
