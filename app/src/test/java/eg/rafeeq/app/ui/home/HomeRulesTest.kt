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

    @Test fun fabFollowsTheScrollRuleOnHomeToo() {
        // Muse's ruling (main, 22 Dec): the button hides on a 24dp scroll down and returns on 24dp up, on home as on
        // every other screen. The 20 Dec "always visible" stub this test used to pin is gone with the ruling.
        val s = AskFabRule.State()
        assertTrue("visible on arrival", s.onScroll(scrollDp = 0f, deltaDp = 0f))
        assertFalse("300dp down hides it", s.onScroll(scrollDp = 300f, deltaDp = 300f))
        assertTrue("a 40dp scroll up brings it back", s.onScroll(scrollDp = 260f, deltaDp = -40f))
        assertTrue("a stop changes nothing", s.onScroll(scrollDp = 260f, deltaDp = 0f))
        assertTrue("returning to the top shows it", s.onScroll(scrollDp = 0f, deltaDp = -320f))
    }
}
