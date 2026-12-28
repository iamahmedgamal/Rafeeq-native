package eg.rafeeq.app.worship

import org.junit.Assert.*
import org.junit.Test

class BookmarkLabelsStoreTest {
    @Test fun roundTripsAndSanitizes() {
        val encoded = BookmarkLabelsStore.encode(mapOf(2 to "ورد الفجر", 50 to "حفظ\tالبقرة"))
        val parsed = BookmarkLabelsStore.parse(encoded)
        assertEquals("ورد الفجر", parsed[2])
        assertEquals("حفظ البقرة", parsed[50])
        assertTrue(BookmarkLabelsStore.parse("9999\tinvalid\nbad").isEmpty())
    }

    @Test fun theLabelsTravelWithTheWorshipGroup() {
        // A name a person gave a page is reading progress, like the page itself: a new phone that pulled the
        // worship document opens the mushaf and finds «ورد الفجر» where they left it (main, 29 Dec 2026).
        assertEquals(
            eg.rafeeq.app.sync.SyncDocs.WORSHIP,
            eg.rafeeq.app.sync.SyncPayloads.docIdForKey(BookmarkLabelsStore.KEY),
        )
    }
}
