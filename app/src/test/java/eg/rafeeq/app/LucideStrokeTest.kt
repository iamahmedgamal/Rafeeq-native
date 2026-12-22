package eg.rafeeq.app

import androidx.compose.ui.graphics.Color
import eg.rafeeq.app.ui.home.LucidePaths
import eg.rafeeq.app.ui.home.LucideStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The active tab's icon is drawn heavier than the other five, as legacy does it. */
class LucideStrokeTest {

    @Test fun activeIsThickerThanInactive() {
        assertEquals(2.3f, LucideStroke.strokeFor(true), 0.001f)
        assertEquals(1.8f, LucideStroke.strokeFor(false), 0.001f)
        assertTrue(LucideStroke.strokeFor(true) > LucideStroke.strokeFor(false))
    }

    @Test fun everyTabIconBuildsAtBothWeights() {
        val sets = mapOf(
            "home" to LucidePaths.home, "landmark" to LucidePaths.landmark, "train" to LucidePaths.train,
            "book_open" to LucidePaths.book_open, "baby" to LucidePaths.baby, "user" to LucidePaths.user
        )
        sets.forEach { (name, paths) ->
            assertTrue("$name has no path data", paths.isNotEmpty())
            listOf(true, false).forEach { active ->
                val v = LucideStroke.icon(paths, LucideStroke.strokeFor(active), Color.Black)
                assertEquals("$name keeps its ${paths.size} paths", paths.size, v.root.size)
                assertEquals(24f, v.viewportWidth, 0.001f)
            }
        }
    }

    @Test fun thePathDataIsTheApprovedIconSetNotAnApproximation() {
        // The tab bar draws the approved family's baked paths (22 Dec), not the Lucide strokes it used to: each tab
        // icon is one baked string, so the guard is the shape of that string rather than a stroke count. A wrong
        // copy of the family still shows up here instead of on the tab bar.
        // The counts are the family's own baked subpaths (22 Dec): a wrong copy of the file changes them.
        assertEquals(1, LucidePaths.landmark.size)
        assertEquals(5, LucidePaths.train.size)
        assertTrue(LucidePaths.home.first().startsWith("M 3 10.25L 12 3.25L 21 10.25"))
    }
}
