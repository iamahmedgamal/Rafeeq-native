package eg.rafeeq.app

import eg.rafeeq.app.community.ui.FeedRefresh
import eg.rafeeq.app.dawn.DawnPress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Main's ruling (29 Dec 2026): every press answers inside 100ms, and the answer has to be provable
 * without an emulator. The two screens that cannot be reached from the harness - the 4am keypad
 * (exported="false", no adb route) and the community refresh (needs a signed-in account) - are
 * asserted here as behaviour, not as pixels.
 */
class TapAnswerTest {

    @Test
    fun dawnKeySinksOnThePressAndComesBack() {
        assertEquals(1f, DawnPress.scale(pressed = false), 0f)
        assertEquals(0.96f, DawnPress.scale(pressed = true), 0f)
        assertTrue(
            "the sink has to land inside the press, not after it",
            DawnPress.ANIM_MS in 1..100,
        )
    }

    @Test
    fun refreshShowsWorkWhileAReloadIsInFlight() {
        assertTrue(FeedRefresh.showsSpinner(busy = true, loading = false))
        assertTrue(FeedRefresh.showsSpinner(busy = false, loading = true))
        assertFalse(FeedRefresh.showsSpinner(busy = false, loading = false))
    }

    @Test
    fun theComposablesReadThoseAnswersInsteadOfRepeatingThem() {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        val dawn = File(root, "eg/rafeeq/app/dawn/DawnAlarmActivity.kt").readText()
        val feed = File(root, "eg/rafeeq/app/community/ui/CommunityFeedScreen.kt").readText()
        assertTrue("the keypad must read DawnPress.scale", dawn.contains("targetValue = DawnPress.scale(pressed)"))
        assertTrue("the keypad must read DawnPress.ANIM_MS", dawn.contains("durationMillis = DawnPress.ANIM_MS"))
        assertTrue(
            "the refresh button must read FeedRefresh.showsSpinner",
            feed.contains("FeedRefresh.showsSpinner(modBusy, refreshing)"),
        )
    }
}
