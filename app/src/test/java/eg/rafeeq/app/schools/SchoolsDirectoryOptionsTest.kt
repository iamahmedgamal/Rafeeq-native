package eg.rafeeq.app.schools

import org.junit.Assert.*
import org.junit.Test

class SchoolsDirectoryOptionsTest {
    private val rows = listOf(
        SchoolsLogic.School("1","مدرسة أ","يابانية",gov="القاهرة",stages=listOf("الابتدائي")),
        SchoolsLogic.School("2","مدرسة ب","أزهر",gov="القاهرة",stages=listOf("الثانوي")),
        SchoolsLogic.School("3","مدرسة ج","حكومي",gov="غير محدد")
    )
    @Test fun typesComeFromActualRowsAndOtherFilters() {
        val keys = SchoolsLogic.typeOptions(rows, region="القاهرة")
        assertTrue(keys.contains(SchoolsLogic.typeKey("يابانية")))
        assertTrue(keys.contains(SchoolsLogic.typeKey("أزهر")))
        assertFalse(keys.contains(SchoolsLogic.typeKey("حكومي")))
        assertEquals(listOf("2"),SchoolsLogic.filter(rows,type=SchoolsLogic.typeKey("أزهر"),region="القاهرة").map{it.id})
    }
    @Test fun selectedTypeStaysVisibleEvenWhenUnavailable() {
        val selected = SchoolsLogic.typeKey("أزهر")
        assertTrue(SchoolsLogic.typeOptions(rows,stage="الابتدائي",selected=selected).contains(selected))
        assertTrue(SchoolsLogic.filter(rows,type=selected,stage="الابتدائي").isEmpty())
    }
    @Test fun privateAzharSourceKeyRemainsDistinct() {
        val actual = SchoolsLogic.School("4","معهد تجريبي","ازهري خاص")
        val key = SchoolsLogic.typeKey(actual.type)
        assertEquals("ازهري خاص",key)
        assertTrue(SchoolsLogic.typeOptions(listOf(actual)).contains(key))
        assertEquals(listOf("4"),SchoolsLogic.filter(listOf(actual),type=key).map{it.id})
    }
    @Test fun unidentifiedRegionKeepsItsExistingCanonicalKey() {
        assertEquals("أخرى",SchoolsLogic.schoolRegion(rows[2]))
        assertEquals(listOf("3"),SchoolsLogic.filter(rows,region="أخرى").map{it.id})
    }
}
