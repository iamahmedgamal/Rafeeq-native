package eg.rafeeq.app.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAvailabilityRulesTest {
    @Test fun settledPrayerRequestWithoutNextNeverKeepsSpinner() {
        assertFalse(HomeRules.prayerUnavailable(false, false))
        assertFalse(HomeRules.prayerUnavailable(false, true))
        assertTrue(HomeRules.prayerUnavailable(true, false))
        assertFalse(HomeRules.prayerUnavailable(true, true))
    }

    @Test fun cachedPrayerNeedsWarningOnlyWhenNextIsShownAndIdentityNotVerified() {
        val cairo = "Cairo|null|null|5|SHAFI|SEVENTH"
        val alex = "Alexandria|null|null|5|SHAFI|SEVENTH"
        assertFalse(HomeRules.cachedPrayerPlaceUnconfirmed(true, cairo, cairo))
        assertTrue(HomeRules.cachedPrayerPlaceUnconfirmed(true, cairo, alex))
        assertTrue(HomeRules.cachedPrayerPlaceUnconfirmed(true, null, cairo))
        assertTrue(HomeRules.cachedPrayerPlaceUnconfirmed(true, cairo, null))
        assertTrue(HomeRules.cachedPrayerPlaceUnconfirmed(true, "", cairo))
        assertTrue(HomeRules.cachedPrayerPlaceUnconfirmed(true, cairo, ""))
        assertTrue(HomeRules.cachedPrayerPlaceUnconfirmed(true, cairo, cairo.replace("SHAFI", "HANAFI")))
        assertFalse(HomeRules.cachedPrayerPlaceUnconfirmed(false, cairo, alex))
        assertFalse(HomeRules.cachedPrayerPlaceUnconfirmed(false, null, null))
    }

    @Test fun disabledFxDoesNotLeaveAnEmptyCard() {
        assertFalse(HomeRules.showWeatherFx(false, false))
        assertTrue(HomeRules.showWeatherFx(false, true))
        assertTrue(HomeRules.showWeatherFx(true, false))
        assertTrue(HomeRules.showWeatherFx(true, true))
    }
}
