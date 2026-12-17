package parity.schools

import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.schools.ui.DirectoryPhase
import eg.rafeeq.app.schools.ui.Filters
import eg.rafeeq.app.schools.ui.SchoolsUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Area chips: «الكل» first, single selection, ANDed with search, reset when the region changes. */
class SchoolsAreaFilterTest {

    private val rows = listOf(
        SchoolsLogic.School(id = "1", name = "مدرسة النور", area = "المعادي", gov = "القاهرة"),
        SchoolsLogic.School(id = "2", name = "مدرسة الأمل", area = "مدينة نصر", gov = "القاهرة"),
        SchoolsLogic.School(id = "3", name = "مدرسة النور الدولية", area = "الدقي", gov = "الجيزة")
    )

    private fun ui() = SchoolsUi(rows = rows)

    @Test
    fun areaOptionsStartWithAllAndFollowRegion() {
        val all = ui().areaOptions
        assertEquals(SchoolsLogic.ALL, all.first())
        assertTrue(all.contains("القاهرة · المعادي"))
        val cairo = ui().withFilters(Filters(region = "القاهرة"))
        assertTrue(cairo.areaOptions.contains("القاهرة · المعادي"))
        assertTrue(cairo.areaOptions.none { it.contains("الدقي") })
    }

    @Test
    fun areaAndSearchCombine() {
        val picked = ui().withFilters(Filters(area = "القاهرة · المعادي"))
        assertEquals(listOf("1"), picked.filtered.map { it.id })
        val searched = picked.withFilters(picked.filters.copy(query = "الأمل"))
        assertEquals(DirectoryPhase.NO_RESULTS, searched.phase)
        val matched = picked.withFilters(picked.filters.copy(query = "النور"))
        assertEquals(listOf("1"), matched.filtered.map { it.id })
    }

    @Test
    fun regionChangeResetsAreaToAll() {
        val inCairo = ui().withFilters(Filters(region = "القاهرة"))
        val picked = inCairo.withFilters(inCairo.filters.copy(area = "القاهرة · المعادي"))
        assertEquals("القاهرة · المعادي", picked.filters.area)
        val moved = picked.withFilters(picked.filters.copy(region = "الجيزة و6 أكتوبر"))
        assertEquals(SchoolsLogic.ALL, moved.filters.area)
    }

    @Test
    fun unknownAreaFallsBackToAll() {
        val picked = ui().withFilters(Filters(area = "منطقة مش موجودة"))
        assertEquals(SchoolsLogic.ALL, picked.filters.area)
    }
}
