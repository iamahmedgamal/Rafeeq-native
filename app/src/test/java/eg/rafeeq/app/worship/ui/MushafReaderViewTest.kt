package eg.rafeeq.app.worship.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the page area draws: the raster, the text, or the not-downloaded card - never nothing. */
class MushafReaderViewTest {
    @Test
    fun textOnlyPageIsThePage() {
        assertTrue(MushafReaderView.showsText(hasText = true, hasImage = false, textMode = false))
        assertFalse(MushafReaderView.showsNotDownloaded(hasText = true, hasImage = false))
    }

    @Test
    fun pageOnNeitherDeviceNorNetworkSaysSo() {
        assertTrue(MushafReaderView.showsNotDownloaded(hasText = false, hasImage = false))
        assertFalse(MushafReaderView.showsText(hasText = false, hasImage = false, textMode = true))
    }

    @Test
    fun rasterIsThePageUntilTheTextIsAskedFor() {
        assertFalse(MushafReaderView.showsText(hasText = true, hasImage = true, textMode = false))
        assertTrue(MushafReaderView.showsText(hasText = true, hasImage = true, textMode = true))
        assertFalse(MushafReaderView.showsNotDownloaded(hasText = true, hasImage = true))
    }

    @Test
    fun rasterWithoutTextIsStillAPage() {
        assertFalse(MushafReaderView.showsText(hasText = false, hasImage = true, textMode = true))
        assertFalse(MushafReaderView.showsNotDownloaded(hasText = false, hasImage = true))
    }
}
