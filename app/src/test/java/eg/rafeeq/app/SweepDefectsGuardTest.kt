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
        // The call carries the transit header now, so it is not a bare `TrainsScreenHost()` any more; the guard
        // is about the host being mounted in a bounded height, not about the argument list being empty.
        val trainsAt = transit.indexOf("TrainsScreenHost(")
        assertTrue("trains host missing", trainsAt >= 0)
        assertFalse(
            "TransitScreen must not scroll on its own: the scaffold owns the scroll",
            transit.contains("verticalScroll(rememberScrollState())"),
        )
        // Muse's ruling (main, 22 Dec): the trains host is mounted in a Surface at fillMaxSize now, not in a
        // weight(1f) Box, so the guard checks the invariant - a bounded height directly above the host - instead of
        // one spelling of it. weight(1f) inside a fillMaxSize column is still bounded, so both pass; what must never
        // pass is the host sitting under an unbounded vertical scroll.
        val above = transit.substring(maxOf(0, trainsAt - 400), trainsAt)
        assertTrue(
            "trains branch must mount the host in a bounded height (fillMaxSize or weight(1f)), not an unbounded scroll",
            above.contains("Modifier.fillMaxSize()") || above.contains("Modifier.weight(1f)"),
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
        // Muse's ruling (main, 22 Dec): the worship screen is titled «صلاتك», not «العبادات». The guard still asks
        // that the scaffold carries its own title rather than the lane drawing one above it - only the word moved.
        assertTrue("worship scaffold must carry its title", worship.lineSequence().firstOrNull { it.contains("ScreenScaffold(") }?.contains("صلاتك") == true)
        // The entry is a card with a drawn dial now; the guard protects that it sits inside
        // the scaffold and opens the compass, not the widget type.
        // 18 Dec: the card now passes a modifier, so the literal call grew a parameter. The guard
        // asks that the entry exists inside the scaffold and opens the compass; the onClick is
        // what carries that, whatever else the call takes.
        val qiblaAt = worship.indexOf("onClick = onOpenQibla")
        assertTrue("worship scaffold missing", scaffoldAt >= 0)
        assertTrue("qibla entry missing inside worship screen", qiblaAt > scaffoldAt)
    }

    @Test
    fun prayerCardLiveLineKeepsClearOfTheCardEdge() {
        // 01-home: the fasting live line sat stuck to the prayer-card
        // image edge over the lit minaret.
        val hero = source("eg/rafeeq/app/ui/home/PrayerHero.kt")
        // The card's own content inset: the Column that carries the card's minimum height pads 20dp. The old second
        // assertion banned 16dp anywhere in the file, which is a different guard — the «حاول تاني» retry button
        // inside the card pads 16dp and is not the card edge. Narrowed to the line that actually decides it.
        assertTrue(
            "prayer card content inset must be 20dp, not 16dp",
            hero.contains("heightIn(min = 108.dp).clickable(enabled = !noTimesFailed, onClick = onClick).padding(horizontal = 20.dp)"),
        )
        assertTrue("the photograph fills the same content-measured card and has no separate photo height",
            hero.contains("ContentScale.Crop") && hero.contains("alignment = Alignment.Center") &&
                hero.contains("modifier = Modifier.matchParentSize()") && !hero.contains("aspectRatio(1200f / 498f)"))
        assertFalse(
            "the card's content inset must not be 16dp",
            hero.contains("heightIn(min = 108.dp).clickable(enabled = !noTimesFailed, onClick = onClick).padding(horizontal = 16.dp)"),
        )
    }
}
