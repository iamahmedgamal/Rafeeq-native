package eg.rafeeq.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.cards.DailyCard
import eg.rafeeq.app.cards.DailyCardArt
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * الكارت كصورة تصميم على ١٠٨٠×١٠٨٠ (أحمد، 2026-12-23). الكارت الثابت هنا هو نفسه اللي
 * في `src/screenshotTest/resources/golden/daily-card-fees-date-studio.png` — نفس الحقول
 * اللي طلع منها PNG الاستوديو — عشان `DailyCardArtGoldenDiffTest` يقارن الرسمين.
 *
 * لقطات العرض على مقاسات الشاشات في `DailyCardTileShotTest`.
 *
 * اللقطات مش في CI: بتشتغل بـ`-Ppaparazzi=true` (قرار أحمد)، زي باقي لقطات التصميم.
 */
class DailyCardArtShotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 1080,
            screenHeight = 1080,
            density = Density.XXHIGH,
        ),
    )

    private val feesDate = DailyCard(
        id = "advice-fees-date",
        title = "راجع الرسم",
        body = "رفيق بيكتب تاريخ مراجعة كل رسم. راجعه قبل ما تدفع.",
        kind = "advice",
        palette = "nile",
        source = "https://rafeeq-eg.pages.dev/services/",
        attribution = "نصيحة من رفيق، مش حديث ولا آية",
    )

    private val ayah = DailyCard(
        id = "quran-93-5",
        title = "آية الضحى",
        body = "وَلَسَوْفَ يُعْطِيكَ رَبُّكَ فَتَرْضَىٰٓ",
        kind = "devotional",
        palette = "nile",
        source = "https://quran.com/93/5",
    )

    @Test
    fun art_promo_1080() = paparazzi.snapshot("art_promo_1080") {
        RafeeqTheme(theme = "classic") {
            Box(Modifier.fillMaxSize()) { DailyCardArt.CardArt(feesDate, Modifier.fillMaxWidth().aspectRatio(1f)) }
        }
    }

    @Test
    fun art_devotional_1080() = paparazzi.snapshot("art_devotional_1080") {
        RafeeqTheme(theme = "classic") {
            Box(Modifier.fillMaxSize()) { DailyCardArt.CardArt(ayah, Modifier.fillMaxWidth().aspectRatio(1f)) }
        }
    }
}
