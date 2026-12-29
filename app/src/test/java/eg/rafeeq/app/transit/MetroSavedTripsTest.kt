package eg.rafeeq.app.transit

import org.junit.Assert.*
import org.junit.Test

class MetroSavedTripsTest {
    @Test fun roundTripsDeduplicatesAndCaps() {
        val t1 = MetroSavedTripsStore.add(emptyList(), "السادات", "المعادي", "الشغل")
        val t2 = MetroSavedTripsStore.add(t1, "العتبة", "العباسية")
        val t3 = MetroSavedTripsStore.add(t2, "السادات", "المعادي", "البيت")
        assertEquals(2, t3.size)
        assertEquals("البيت", t3.first().label)
        assertEquals(t3, MetroSavedTripsStore.parse(MetroSavedTripsStore.encode(t3)))
        assertEquals(1, MetroSavedTripsStore.remove(t3, "السادات", "المعادي").size)
    }

    @Test fun rejectsSameStationOrBlank() {
        assertTrue(MetroSavedTripsStore.add(emptyList(), "السادات", "السادات").isEmpty())
        assertTrue(MetroSavedTripsStore.parse("السادات\tالسادات\t\nbad").isEmpty())
    }

    @Test fun computesTrainDirectionAlongLine() {
        val line1 = listOf("حلوان", "المعادي", "السادات", "الشهداء", "المرج الجديدة")
        assertEquals("المرج الجديدة", MetroSavedTripsStore.trainDirection(line1, "المعادي", "الشهداء"))
        assertEquals("حلوان", MetroSavedTripsStore.trainDirection(line1, "الشهداء", "المعادي"))
        assertNull(MetroSavedTripsStore.trainDirection(line1, "المعادي", "محطة غير موجودة"))
    }
}
