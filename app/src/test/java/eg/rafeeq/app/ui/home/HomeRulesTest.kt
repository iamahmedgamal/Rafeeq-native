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

    @Test fun fabStaysVisibleThroughEveryScroll() {
        // Muse's decision (20 Dec, through main): the button floats on every screen, so the home rule that used to
        // hide it on arrival and on scroll down is gone. The same commit that removed it moves this test.
        val s = AskFabRule.State()
        assertTrue(s.onScroll(scrollDp = 0f, deltaDp = 0f))
        assertTrue(s.onScroll(scrollDp = 300f, deltaDp = 300f))
        assertTrue(s.onScroll(scrollDp = 260f, deltaDp = -40f))
        assertTrue(s.onScroll(scrollDp = 260f, deltaDp = 0f))
        assertTrue(s.onScroll(scrollDp = 320f, deltaDp = 57f))
        assertTrue(s.onScroll(scrollDp = 0f, deltaDp = -320f))
    }
}
