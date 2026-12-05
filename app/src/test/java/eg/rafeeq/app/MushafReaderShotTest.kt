package eg.rafeeq.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.worship.ui.MushafPageSource
import eg.rafeeq.app.worship.ui.MushafReaderScreen
import org.junit.Rule
import org.junit.Test

/** The reader at 320dp: the top chrome over a page, and the not-downloaded state. */
class MushafReaderShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 3400, density = Density.XHIGH)
    )

    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("${name}_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } } }
    }

    /** A stand-in page: a cream sheet with ruled lines, so the shot shows the frame and the fit, not real text. */
    private fun fakePage(): ImageBitmap {
        val bmp = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(AColor.rgb(253, 250, 240))
        val paint = Paint().apply { color = AColor.rgb(30, 30, 30); strokeWidth = 3f }
        var y = 70f
        while (y < 860f) {
            c.drawLine(60f, y, 540f, y, paint)
            y += 34f
        }
        return bmp.asImageBitmap()
    }

    private val withPage = object : MushafPageSource {
        override fun page(page: Int) = fakePage()
    }

    @Test fun reader320() = both("reader_320") {
        MushafReaderScreen(AppServices(store = MemoryStore()), startPage = 42, pages = withPage, onClose = {})
    }

    /** Nothing on disk: the reader has to say so instead of showing an empty sheet. */
    /** With page text available the top bar offers «آيات الصفحة»; the text branch is rendered below. */
    @Test fun readerText320() {
        val text = object : eg.rafeeq.app.worship.ui.MushafPageText {
            override fun page(page: Int) = eg.rafeeq.app.worship.MushafPage(
                page, 1, 1, "سُورَةُ ٱلْفَاتِحَةِ",
                listOf(
                    eg.rafeeq.app.worship.PageAyah(1, 1, "سُورَةُ ٱلْفَاتِحَةِ", 1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"),
                    eg.rafeeq.app.worship.PageAyah(2, 1, "سُورَةُ ٱلْفَاتِحَةِ", 2, "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ"),
                    eg.rafeeq.app.worship.PageAyah(3, 1, "سُورَةُ ٱلْفَاتِحَةِ", 3, "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ")
                )
            )
        }
        both("reader_text_320") { MushafReaderScreen(AppServices(store = MemoryStore()), startPage = 1, text = text, onClose = {}) }
    }

    private val fakeText = object : eg.rafeeq.app.worship.ui.MushafPageText {
        override fun page(page: Int) = eg.rafeeq.app.worship.MushafPage(
            page, 1, 1, "سُورَةُ ٱلْفَاتِحَةِ",
            listOf(
                eg.rafeeq.app.worship.PageAyah(1, 1, "سُورَةُ ٱلْفَاتِحَةِ", 1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"),
                eg.rafeeq.app.worship.PageAyah(2, 1, "سُورَةُ ٱلْفَاتِحَةِ", 2, "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ"),
                eg.rafeeq.app.worship.PageAyah(3, 1, "سُورَةُ ٱلْفَاتِحَةِ", 3, "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ")
            )
        )
    }

    /** The recitation strip with no engine behind it: the chip row, and the tilawa error on a play tap. */
    @Test fun readerRecitation320() {
        both("reader_recitation_320") {
            MushafReaderScreen(AppServices(store = MemoryStore()), startPage = 1, text = fakeText, onClose = {})
        }
    }

    @Test fun readerEmpty320() = both("reader_empty_320") {
        MushafReaderScreen(AppServices(store = MemoryStore()), startPage = 42, onClose = {})
    }
}
