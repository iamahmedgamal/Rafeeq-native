package eg.rafeeq.app

import eg.rafeeq.app.ui.kit.SourceEntry
import eg.rafeeq.app.ui.kit.cleanSources
import eg.rafeeq.app.ui.kit.sourceHost
import org.junit.Assert.assertEquals
import org.junit.Test

/** One icon, one sheet: the list behind it is web-only, deduped, never anonymous. */
class SourcesSheetTest {
    @Test fun cleanSourcesDropsNonWebAndDuplicates() {
        val clean = cleanSources(
            listOf(
                SourceEntry("بيبسي", "https://example.com/pepsi"),
                SourceEntry("تكرار", "https://example.com/pepsi"),
                SourceEntry("ملف", "file:///etc/passwd"),
                SourceEntry("فارغ", ""),
                SourceEntry("", "https://www.example.org/report"),
            ),
        )
        assertEquals(2, clean.size)
        assertEquals("بيبسي", clean[0].label)
        assertEquals("example.org", clean[1].label)
    }

    @Test fun sourceHostStripsSchemeWwwAndPath() {
        assertEquals("example.com", sourceHost("https://www.example.com/a/b"))
        assertEquals("example.com", sourceHost("http://example.com"))
    }
}
