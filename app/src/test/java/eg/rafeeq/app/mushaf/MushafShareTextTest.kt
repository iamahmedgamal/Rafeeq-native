package eg.rafeeq.app.mushaf

import eg.rafeeq.app.i18n.Strings
import org.junit.Test
import org.junit.Assert.*
import java.io.File

class MushafShareTextTest {
    @Test fun exactSelectionUsesEachOwnCitation() {
        Strings.lang = "ar"
        val verses = listOf(
            MushafAyahinfo.PageAyah(7, 1, "سورة الفاتحة", 7, "verse-one"),
            MushafAyahinfo.PageAyah(1, 2, "البقرة", 8, "verse-two"),
            MushafAyahinfo.PageAyah(2, 2, "البقرة", 9, "not-selected")
        )
        assertEquals("verse-one\n(سورة الفاتحة، آية 7)\nverse-two\n(سورة البقرة، آية 1)", selectionShareText(verses, 0..1))
        assertTrue(selectionShareText(verses, 5..6).isEmpty())
    }
    @Test fun androidWiringUsesChooserAndScopedUriNotPackagePrecheck() {
        val dir = listOf(File("src/main/java/eg/rafeeq/app/mushaf"), File("app/src/main/java/eg/rafeeq/app/mushaf")).first { it.isDirectory }
        val source = File(dir,"MushafShare.kt").readText()
        for (expected in listOf("Intent.ACTION_SEND", "Intent.createChooser", "FLAG_ACTIVITY_NEW_TASK", "FLAG_GRANT_READ_URI_PERMISSION", "FileProvider.getUriForFile", "image/png", "text/plain", "amiri_quran", "ShareCards.DOWNLOAD_URL", "ClipData.newRawUri")) assertTrue(expected,source.contains(expected))
        assertFalse(source.contains("resolveActivity"))
        assertFalse(source.contains("setEllipsize"))
    }
}
