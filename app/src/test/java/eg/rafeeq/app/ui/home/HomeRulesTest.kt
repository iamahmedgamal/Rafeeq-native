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

    @Test fun fabShowsAtTopHidesDownShowsUp() {
        // At top: always visible, whatever the delta.
        assertTrue(AskFabRule.nextVisible(previous = false, scrollDp = 0f, deltaDp = 40f))
        assertTrue(AskFabRule.nextVisible(previous = true, scrollDp = 10f, deltaDp = 0f))
        // Scroll down past threshold: hide. Scroll up: show.
        assertFalse(AskFabRule.nextVisible(previous = true, scrollDp = 300f, deltaDp = 20f))
        assertTrue(AskFabRule.nextVisible(previous = false, scrollDp = 300f, deltaDp = -20f))
        // Small jitter / stop: state holds (no show-on-stop).
        assertEquals(false, AskFabRule.nextVisible(previous = false, scrollDp = 300f, deltaDp = 0f))
        assertEquals(true, AskFabRule.nextVisible(previous = true, scrollDp = 300f, deltaDp = 3f))
        assertEquals(false, AskFabRule.nextVisible(previous = false, scrollDp = 300f, deltaDp = -3f))
    }
}
