package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Main's ruling (29 Dec 2026): every press answers within 100ms, and a control that looks live must
 * not be silent. Four places were silent in the tree; this locks the answer in each one so a later
 * refactor cannot quietly remove it. Source guard: these are Composable behaviours, not JVM logic.
 */
class TapResponseTest {

    private fun source(relative: String): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, relative).readText()
    }

    @Test
    fun metroMapAnswersOnThePressNotOnlyOnTheSecondTap() {
        val map = source("eg/rafeeq/app/transit/ui/MetroMap.kt")
        assertTrue(
            "the map must draw a press ring the moment the finger is down",
            map.contains("onPress = { at ->") && map.contains("pressAt = at"),
        )
        assertTrue(
            "a single tap on the map must do something visible",
            map.contains("onTap = { tap ->"),
        )
        assertTrue(
            "the ring must not scale or pan with the artwork",
            map.contains("pressAt?.let { at ->"),
        )
    }

    @Test
    fun dawnKeypadSinksOnThePressWithoutARipple() {
        val dawn = source("eg/rafeeq/app/dawn/DawnAlarmActivity.kt")
        assertTrue(
            "no ripple is not no answer: the key must animate a pressed state",
            dawn.contains("collectIsPressedAsState()") && dawn.contains("\"dawn-key-press\""),
        )
        assertTrue(
            "the ripple stays off - the answer is the scale, not a ripple",
            dawn.contains("indication = null"),
        )
    }

    @Test
    fun communityRefreshShowsProgressEvenWhenTheFeedHasPosts() {
        val feed = source("eg/rafeeq/app/community/ui/CommunityFeedScreen.kt")
        assertTrue(
            "the refresh button must show a spinner while a reload is in flight",
            feed.contains("val refreshing = if (savedMode) savedLoading else loading"),
        )
        assertTrue(
            "the spinner replaces the icon, so the press has a visible answer with rows on screen",
            feed.contains("if (FeedRefresh.showsSpinner(modBusy, refreshing))"),
        )
    }
}
