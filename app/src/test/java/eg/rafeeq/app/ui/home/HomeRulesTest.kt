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
        // Muse's exact sequence (main, 22 Dec): (0,0) visible, (300,300) hidden, (260,-40) visible, (320,57) hidden,
        // (0,-320) visible. The 20 Dec "always visible" stub this test used to pin is gone with the ruling.
        val s = AskFabRule.State()
        assertTrue("(0,0) is visible", s.onScroll(scrollDp = 0f, deltaDp = 0f))
        assertFalse("(300,300) is hidden", s.onScroll(scrollDp = 300f, deltaDp = 300f))
        assertTrue("(260,-40) is visible", s.onScroll(scrollDp = 260f, deltaDp = -40f))
        assertFalse("(320,57) is hidden", s.onScroll(scrollDp = 320f, deltaDp = 57f))
        assertTrue("(0,-320) is visible", s.onScroll(scrollDp = 0f, deltaDp = -320f))
    }
}
