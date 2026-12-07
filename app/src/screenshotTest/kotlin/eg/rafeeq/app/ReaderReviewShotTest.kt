package eg.rafeeq.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.worship.MushafPage
import eg.rafeeq.app.worship.PageAyah
import eg.rafeeq.app.worship.ui.MushafPageText
import eg.rafeeq.app.worship.ui.MushafReaderScreen
import org.junit.Rule
import org.junit.Test

/**
 * The reader at 3x, day and night, after d1de4e9: the surah name in the ayah label, no «select» control, two
 * labelled mode pills, and the night highlight on the current ayah. Framed at 960x1000 because a frame over
 * 1000px is downsized and the labels stop being legible.
 */
class ReaderReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 1000, density = Density.XHIGH)
    )

    private val text = object : MushafPageText {
        override fun page(page: Int) = MushafPage(
            page, 1, 1, "سُورَةُ ٱلْفَاتِحَةِ",
            listOf(
                PageAyah(1, 1, "سُورَةُ ٱلْفَاتِحَةِ", 1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"),
                PageAyah(2, 1, "سُورَةُ ٱلْفَاتِحَةِ", 2, "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ"),
                PageAyah(3, 1, "سُورَةُ ٱلْفَاتِحَةِ", 3, "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"),
                PageAyah(4, 1, "سُورَةُ ٱلْفَاتِحَةِ", 4, "مَٰلِكِ يَوْمِ ٱلدِّينِ"),
                PageAyah(5, 1, "سُورَةُ ٱلْفَاتِحَةِ", 5, "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ")
            )
        )
    }

    private fun shot(name: String, dark: Boolean, c: @Composable () -> Unit) {
        paparazzi.snapshot(name) {
            RafeeqTheme(theme = "classic", forceDark = dark) { Surface(Modifier.fillMaxSize()) { c() } }
        }
    }

    /**
     * The reader carries its own three modes, so the app theme does not decide the page colour: legacy's control
     * reads «نهاري» / «ورقي» / «ليلي» from the reader's own state (Worship.jsx:940). Each mode is seeded here.
     */
    @Composable private fun reader(mode: String) = MushafReaderScreen(
        AppServices(store = MemoryStore(mapOf("rafeeq_mushaf_mode" to mode))), startPage = 1, text = text, onClose = {}
    )

    @Test fun readerDay() = shot("reader_review_day", false) { reader("day") }
    @Test fun readerSepia() = shot("reader_review_sepia", false) { reader("sepia") }
    @Test fun readerNight() = shot("reader_review_night", true) { reader("night") }
}
