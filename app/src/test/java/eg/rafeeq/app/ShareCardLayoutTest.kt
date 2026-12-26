package eg.rafeeq.app

import eg.rafeeq.app.share.ShareCardLayout
import eg.rafeeq.app.share.ShareCards
import org.junit.Assert.*
import org.junit.Test

class ShareCardLayoutTest {
    @Test fun extremeValuesCannotSqueezeLabelOrExitCard() {
        for (english in listOf(false, true)) for (numbered in listOf(false,true)) {
            val row = ShareCardLayout.columns(100000f, true, numbered, english)
            assertTrue(row.labelWidth > 0)
            assertTrue(row.valueWidth > 0)
            assertTrue(row.labelX >= ShareCardLayout.PAD)
            assertTrue(row.valueX >= ShareCardLayout.PAD)
            assertTrue(row.labelX + row.labelWidth <= ShareCardLayout.WIDTH - ShareCardLayout.PAD)
            assertTrue(row.valueX + row.valueWidth <= ShareCardLayout.WIDTH - ShareCardLayout.PAD)
            assertTrue(row.labelX + row.labelWidth <= row.valueX || row.valueX + row.valueWidth <= row.labelX)
        }
    }

    @Test fun columnsMirrorByLanguageAndNumberedRowsStartAtReadingEdge() {
        val ar = ShareCardLayout.columns(250f,true,false,false)
        val en = ShareCardLayout.columns(250f,true,false,true)
        assertTrue(ar.labelX > ar.valueX)
        assertTrue(en.labelX < en.valueX)
        val arNumber = ShareCardLayout.columns(250f,true,true,false)
        val enNumber = ShareCardLayout.columns(250f,true,true,true)
        assertTrue(arNumber.valueX > arNumber.labelX)
        assertTrue(enNumber.valueX < enNumber.labelX)
        assertEquals(ShareCardLayout.CONTENT_WIDTH, ShareCardLayout.columns(0f,false,false,true).labelWidth)
    }

    @Test fun heightUsesMeasuredWrappedTextAndRejectsExcessiveBitmap() {
        assertEquals(78,ShareCardLayout.rowHeight(16,20))
        assertEquals(238,ShareCardLayout.rowHeight(200,100))
        assertFalse(ShareCardLayout.renderableHeight(5000))
        assertTrue(ShareCardLayout.renderableHeight(2200))
    }

    @Test fun explicitTextOnlyKeepsAllRowsAndUntouchedQualifiers() {
        val docs=(1..13).map { "Document $it " + "long ".repeat(60) }
        val spec=ShareCards.servicePapers("Example",docs,english=true)
        assertEquals(9,spec.rows.size)
        assertTrue(spec.truncated)
        val text=ShareCards.textOnly(spec)
        assertTrue(text.contains(docs.last().trim()))
        assertTrue(text.contains("Check with the official authority"))
        assertTrue(text.endsWith(ShareCards.DOWNLOAD_URL))
    }

    @Test fun trimmedFieldsFlagAndPlainTextKeepsCaution() {
        val spec=ShareCards.product("مثال","Not boycotted","x".repeat(250),"مصر",emptyList(),english=true)
        assertTrue(spec.truncated)
        val text=ShareCards.shareText(spec,withImage=false)
        assertTrue(text.contains("doesn't mean it isn't boycotted"))
        assertTrue(text.endsWith("Download Rafeeq free: "+ShareCards.DOWNLOAD_URL))
        assertEquals(2,ShareCards.shareText(spec).lines().size)
    }
}
