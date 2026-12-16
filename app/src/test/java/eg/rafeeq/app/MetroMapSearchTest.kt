package eg.rafeeq.app

import eg.rafeeq.app.transit.ui.foldStationName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Map station search must match how people actually type station names. */
class MetroMapSearchTest {
    @Test fun hamzaLessTypingFindsHamzaNames() {
        assertTrue(foldStationName("إمبابة").contains(foldStationName("امبابة")))
        assertTrue(foldStationName("الأوبرا").contains(foldStationName("الاوبرا")))
        assertTrue(foldStationName("أحمد عرابي").contains(foldStationName("احمد")))
        assertTrue(foldStationName("ألف مسكن").contains(foldStationName("الف مسكن")))
    }

    @Test fun yaAndHaVariantsFold() {
        assertTrue(foldStationName("حدائق المعادي").contains(foldStationName("حدايق")))
        assertTrue(foldStationName("المعادي").contains(foldStationName("المعادى")))
        assertEquals(foldStationName("محطة"), foldStationName("محطه"))
    }

    @Test fun plainNamesUnchanged() {
        assertEquals("حلوان", foldStationName("حلوان"))
        assertEquals("الشهداء", foldStationName("الشهداء"))
    }
}
