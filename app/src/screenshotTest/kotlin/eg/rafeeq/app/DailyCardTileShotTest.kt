package eg.rafeeq.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.cards.DailyCard
import eg.rafeeq.app.cards.DailyCardTile
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * بطاقة اليوم جوه الشاشة على ٣٢٠ و٣٩٣ و٤٣٠dp في الثيمين (شرط الـmain، 2026-12-23):
 * الكارت بيتعرض بعرض الشاشة، فالمقاسات دي بتورّي إن الرسم سليم على أصغر وأكبر شاشة،
 * وإن مفيش نص بيتقطع ولا لوجو بيدخل على الكلام.
 *
 * الجهاز عرضه ٤٣٠dp (أكبر مقاس)، والـBox اللي جواه بيعيّن عرض كل لقطة.
 */
class DailyCardTileShotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 1290, // 430dp عند XXHIGH
            screenHeight = 3600,
            density = Density.XXHIGH,
        ),
    )

    private val card = DailyCard(
        id = "advice-fees-date",
        title = "راجع الرسم",
        body = "رفيق بيكتب تاريخ مراجعة كل رسم. راجعه قبل ما تدفع.",
        kind = "advice",
        palette = "nile",
        source = "https://rafeeq-eg.pages.dev/services/",
        attribution = "نصيحة من رفيق، مش حديث ولا آية",
    )

    private fun tile(name: String, widthDp: Int, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Box(Modifier.fillMaxSize().background(if (dark) Color.Black else Color.White).padding(16.dp)) {
                Box(Modifier.width(widthDp.dp)) { DailyCardTile(card) }
            }
        }
    }

    @Test fun tile_320_light() = tile("tile_320_light", 320, false)
    @Test fun tile_393_light() = tile("tile_393_light", 393, false)
    @Test fun tile_430_light() = tile("tile_430_light", 430, false)
    @Test fun tile_320_dark() = tile("tile_320_dark", 320, true)
    @Test fun tile_393_dark() = tile("tile_393_dark", 393, true)
    @Test fun tile_430_dark() = tile("tile_430_dark", 430, true)
}
