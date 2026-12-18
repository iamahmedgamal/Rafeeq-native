package eg.rafeeq.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for the 2026-12-14 screen-sweep defects (01-home, 04-worship,
 * 07-trains). Source-pattern checks only: they stop the exact shapes that
 * broke from coming back; the emulator sweep pictures remain the proof.
 * The floating R button covering content at a scroll position is Ahmed's
 * settled design and is deliberately NOT guarded against here.
 */
class SweepDefectsGuardTest {

    private fun source(path: String): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, path).readText()
    }

    @Test
    fun trainsLazyColumnIsNotInsideTheVerticalScrollColumn() {
        // 07-trains died to the launcher: a fillMaxSize LazyColumn inside a
        // verticalScroll Column is measured with infinite max height and
        // throws at layout time. The trains host must sit in the bounded
        // (weight) branch, before/outside the scrolling branch.
        // 2026-12-16: the scroll moved out of this screen entirely — the scaffold owns it now, and
        // TransitScreen has no verticalScroll of its own. The invariant the guard protects is the
        // same one: the trains host must sit in a bounded height, never in an unbounded scroll.
        val transit = source("eg/rafeeq/app/transit/ui/TransitScreen.kt")
        val trainsAt = transit.indexOf("TrainsScreenHost()")
        assertTrue("trains host missing", trainsAt >= 0)
        assertFalse(
            "TransitScreen must not scroll on its own: the scaffold owns the scroll",
            transit.contains("verticalScroll(rememberScrollState())"),
        )
        assertTrue(
            "trains branch must bound the LazyColumn height with weight(1f)",
            transit.contains("Box(Modifier.weight(1f))"),
        )
    }

    @Test
    fun qiblaEntryLivesInsideTheWorshipScaffoldNotAboveIt() {
        // 04-worship: «اتجاه القبلة» sat above the scaffold header, against
        // the status bar, because the lane wrapped the screen in a Column
        // with a TextButton on top.
        val lane = source("eg/rafeeq/app/lanes/WorshipLane.kt")
        assertFalse(
            "lane must not render its own qibla button above the screen",
            lane.contains("TextButton(onClick = { nav.push(\"qibla\") })"),
        )
        val worship = source("eg/rafeeq/app/worship/ui/WorshipScreen.kt")
        // The title now goes through WorshipChrome.tr, so the guard looks for the call and the word
        // on the same line instead of one exact literal.
        val scaffoldAt = worship.indexOf("ScreenScaffold(")
        assertTrue("worship scaffold must carry its title", worship.lineSequence().firstOrNull { it.contains("ScreenScaffold(") }?.contains("العبادات") == true)
        // The entry is a card with a drawn dial now; the guard protects that it sits inside
        // the scaffold and opens the compass, not the widget type.
        // The card takes a modifier now (Muse's full-width change, 17 Dec), so the guard looks for
        // the click target rather than one exact call shape — what it protects is that the entry is
        // inside the scaffold and opens the compass.
        val qiblaAt = worship.indexOf("onClick = onOpenQibla")
        assertTrue("worship scaffold missing", scaffoldAt >= 0)
        assertTrue("qibla entry missing inside worship screen", qiblaAt > scaffoldAt)
    }

    @Test
    fun prayerCardLiveLineKeepsClearOfTheCardEdge() {
        // 01-home: the fasting live line sat stuck to the prayer-card
        // image edge over the lit minaret.
        val hero = source("eg/rafeeq/app/ui/home/PrayerHero.kt")
        // The inset this guard is about is the card's own content column. Checking the whole file
        // for any 16dp also flagged the inner padding of the «حاول تاني» button, which has nothing
        // to do with the card edge.
        val cardLine = hero.lines().first { it.contains("heightIn(min = 140.dp)") || it.contains("heightIn(min = 154.dp)") }
        assertTrue(
            "prayer card content inset must be 20dp, not 16dp",
            cardLine.contains("padding(horizontal = 20.dp)"),
        )
        assertFalse("prayer card content inset must not be 16dp", cardLine.contains("padding(horizontal = 16.dp)"))
    }
}
