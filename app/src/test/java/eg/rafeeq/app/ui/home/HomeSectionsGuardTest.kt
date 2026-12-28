package eg.rafeeq.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The home is never empty for a reason nobody chose (main, 28 Dec 2026): the sections are static data inside the app,
 * and a phone that opened before the dashboard's config landed still gets them. A home the person emptied themselves,
 * or one a published config emptied, is left exactly as it is.
 */
class HomeSectionsGuardTest {

    @Test fun withNoConfigAndNothingDisabledTheHomeHasItsDefaultSections() {
        val cards = HomeModel.defaultCards(health = false)
        assertTrue("the default sections must not be empty", cards.isNotEmpty())
        assertEquals(
            cards.map { it.id },
            HomeModel.guarded(emptyList(), hasLive = false, disabledTabs = emptySet(), health = false).map { it.id },
        )
    }

    @Test fun anEmptyHomeThePersonChoseStaysEmpty() {
        assertTrue(HomeModel.guarded(emptyList(), hasLive = false, disabledTabs = setOf("products"), health = false).isEmpty())
    }

    @Test fun aPublishedConfigThatHidesEverythingIsRespected() {
        assertTrue(HomeModel.guarded(emptyList(), hasLive = true, disabledTabs = emptySet(), health = false).isEmpty())
    }

    @Test fun aListThatAlreadyHasCardsIsNeverReplaced() {
        val one = HomeModel.defaultCards(health = false).take(1)
        assertEquals(one.map { it.id }, HomeModel.guarded(one, hasLive = false, disabledTabs = emptySet(), health = false).map { it.id })
    }

    @Test fun groupsWithNoConfigKeepsEveryDefaultSection() {
        val drawn = HomeModel.groups(health = false, live = null, disabledTabs = emptySet(), userOrder = null).first().cards
        assertEquals(HomeModel.defaultCards(health = false).map { it.id }, drawn.map { it.id })
    }
}
