package eg.rafeeq.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRulesTest {
    @Test fun dailyCardNeverDuplicatesTodayList() {
        // Existing user with today items: mini-list covers today, daily card hides.
        assertFalse(HomeRules.showDailyCard(hasCard = true, isNewUser = false, todayAny = true, edit = false))
        // Existing user, nothing today: daily card shows below the grid.
        assertTrue(HomeRules.showDailyCard(hasCard = true, isNewUser = false, todayAny = false, edit = false))
        // New user: daily card shows even with today items.
        assertTrue(HomeRules.showDailyCard(hasCard = true, isNewUser = true, todayAny = true, edit = false))
        // No card / edit mode: never.
        assertFalse(HomeRules.showDailyCard(hasCard = false, isNewUser = true, todayAny = false, edit = false))
        assertFalse(HomeRules.showDailyCard(hasCard = true, isNewUser = true, todayAny = false, edit = true))
    }

    @Test fun tourIsNewUserOnly() {
        assertTrue(HomeRules.showTour(isNewUser = true, edit = false))
        assertFalse(HomeRules.showTour(isNewUser = false, edit = false))
        assertFalse(HomeRules.showTour(isNewUser = true, edit = true))
    }

    @Test fun fabHiddenOnArrivalHidesDownShowsUp() {
        // Arrival at the top: hidden, so the first viewport (the reorder
        // hint under «الأقسام الرئيسية») is read uncovered.
        val s = AskFabRule.State()
        assertFalse(s.onScroll(scrollDp = 0f, deltaDp = 0f))
        // Scroll down past the accumulated threshold: still hidden.
        assertFalse(s.onScroll(scrollDp = 300f, deltaDp = 300f))
        // Scroll up past the threshold: show.
        assertTrue(s.onScroll(scrollDp = 260f, deltaDp = -40f))
        // Small jitter / stop: state holds (no show-on-stop, no timed return).
        assertEquals(true, s.onScroll(scrollDp = 260f, deltaDp = 0f))
        assertEquals(true, s.onScroll(scrollDp = 263f, deltaDp = 3f))
        // Down again hides; returning to the top shows.
        assertFalse(s.onScroll(scrollDp = 320f, deltaDp = 57f))
        assertTrue(s.onScroll(scrollDp = 0f, deltaDp = -320f))
    }
}
