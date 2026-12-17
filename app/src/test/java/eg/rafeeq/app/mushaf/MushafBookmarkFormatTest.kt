package eg.rafeeq.app.mushaf

import eg.rafeeq.app.worship.WirdResumeReader
import eg.rafeeq.app.worship.WorshipStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Muse's evening notes (2026-12-17): «MushafSettings يخزن بفاصلة بينما WirdResume بصيغة JSON».
 * The reader wrote a comma list while the section parses JSON only, so a page marked in the reader
 * never appeared in the section. One format now, and a legacy comma value heals on read.
 */
class MushafBookmarkFormatTest {

    private class Memory : MushafKeyValue, WorshipStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String): String? = map[key]
        override fun set(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    @Test
    fun aBookmarkWrittenByTheReaderIsReadByTheSection() {
        val store = Memory()
        val settings = MushafSettings(store)
        settings.toggleBookmark(604)
        assertEquals("[604]", store.map[MushafSettings.KEY_BOOKMARKS])
        assertEquals(listOf(604), WirdResumeReader.readBookmarks(store))
    }

    @Test
    fun aLegacyCommaListIsHealedToTheJsonArray() {
        val store = Memory()
        store.map[MushafSettings.KEY_BOOKMARKS] = "2,604"
        val settings = MushafSettings(store)
        assertEquals(listOf(2, 604), settings.bookmarks())
        assertEquals("[2,604]", store.map[MushafSettings.KEY_BOOKMARKS])
        assertEquals(listOf(2, 604), WirdResumeReader.readBookmarks(store))
    }

    @Test
    fun togglingOffKeepsTheArrayShape() {
        val store = Memory()
        val settings = MushafSettings(store)
        settings.toggleBookmark(5)
        settings.toggleBookmark(604)
        assertTrue(settings.toggleBookmark(5).not())
        assertEquals("[604]", store.map[MushafSettings.KEY_BOOKMARKS])
    }
}
