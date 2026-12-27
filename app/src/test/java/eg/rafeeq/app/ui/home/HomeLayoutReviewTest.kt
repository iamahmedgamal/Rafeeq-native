package eg.rafeeq.app.ui.home

import org.junit.Assert.*
import org.junit.Test

class HomeLayoutReviewTest {
    @Test fun missingTotalsNeverLookLikeZero() {
        assertNull(HomeLayoutRules.todayAmount(emptyMap()))
        assertNull(HomeLayoutRules.todayAmount(mapOf("expMain" to "unreadable")))
        for (invalid in listOf("NaN", "Infinity", "error", "-1")) {
            assertNull(HomeLayoutRules.todayAmount(mapOf("expTodayNum" to invalid)))
        }
        assertEquals(0.0, HomeLayoutRules.todayAmount(mapOf("expTodayNum" to "0"))!!, 0.0)
        assertEquals(1250.25, HomeLayoutRules.todayAmount(mapOf("expTodayNum" to "1250.25", "expToday" to "Today"))!!, 0.0)
    }

    @Test fun twoTapsUseTheSameOrderAsDroppingOnTheTarget() {
        val ids = listOf("services", "transit", "worship", "goals")
        for (from in ids) for (to in ids) {
            val (selection, initial) = HomeLayoutRules.tap(ids, null, from)
            assertNull(initial)
            assertEquals(from, selection)
            val (remaining, result) = HomeLayoutRules.tap(ids, selection, to)
            assertNull(remaining)
            assertEquals(OrderEditor.drop(ids, from, ids.indexOf(to)), result)
            if (from != to) {
                assertEquals(ids.toSet(), result!!.toSet())
                assertEquals(from, result[ids.indexOf(to)])
            }
        }
    }

    @Test fun changedSectionsCannotRestoreAHiddenTile() {
        val items = listOf("products", "transit")
        assertNull(HomeLayoutRules.tap(items, "hidden", "products").second)
        assertNull(HomeLayoutRules.tap(items, "transit", "hidden").second)
    }

    @Test fun biggerTextGetsMoreRoom() {
        assertEquals(3, HomeLayoutRules.columns(320, 1f))
        assertEquals(2, HomeLayoutRules.columns(320, 1.5f))
        assertEquals(2, HomeLayoutRules.columns(390, 2f))
        assertEquals(1, HomeLayoutRules.columns(280, 2f))
        assertEquals(3, HomeLayoutRules.columns(600, 2f))
    }

    @Test fun badgeShowsTwoDigitsBeforeCapping() {
        assertEquals("12", HomeLayoutRules.badge(12))
        assertEquals("99", HomeLayoutRules.badge(99))
        assertEquals("\u200E99+", HomeLayoutRules.badge(100))
    }

    @Test fun hiddenServicesKeepTheirSlots() {
        assertEquals(listOf("b","hidden","a","new"),
            HomeLayoutRules.keepHidden(listOf("a","hidden","b"), listOf("b","a","new")))
    }

    @Test fun edgeScrollingIsBoundedAndStopsInTheMiddle() {
        assertEquals(-1f, HomeLayoutRules.edgeSpeed(-20f, 400f, 64f), .001f)
        assertEquals(0f, HomeLayoutRules.edgeSpeed(200f, 400f, 64f), .001f)
        assertEquals(.5f, HomeLayoutRules.edgeSpeed(368f, 400f, 64f), .001f)
        assertEquals(1f, HomeLayoutRules.edgeSpeed(420f, 400f, 64f), .001f)
    }
}
