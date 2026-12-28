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
}
