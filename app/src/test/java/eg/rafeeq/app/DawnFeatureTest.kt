package eg.rafeeq.app

import eg.rafeeq.app.dawn.DawnFeature
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Fajr card must not reach a person before the check it leads to does (main, 28 Dec 2026).
 *
 * The wiring shipped to `main` and the verification ladder did not, so a build from the head shows a switch that asks
 * for the camera and exact-alarm permissions and opens a check nobody has reviewed. The flag is the protection, and
 * this test is what keeps the flag from being decorative: it fails if the flag is on, and it fails if the screen stops
 * reading it.
 *
 * Flipping the flag is a deliberate act, in the commit that merges the ladder - which is why the assertion here names
 * that commit instead of pretending the value never changes.
 */
class DawnFeatureTest {

    private fun source(path: String): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, path).readText()
    }

    @Test fun theCardIsOffUntilTheLadderLands() {
        assertFalse(
            "the Fajr card must stay hidden until the verification ladder is in the same tree; turn this on in the " +
                "commit that merges build-check/dawn-ladder, never on its own",
            DawnFeature.CARD_VISIBLE,
        )
    }

    @Test fun theWorshipScreenActuallyReadsTheFlag() {
        val worship = source("eg/rafeeq/app/worship/ui/WorshipScreen.kt")
        assertTrue(
            "the card must be behind DawnFeature.CARD_VISIBLE; calling DawnAlarmCard unconditionally puts a " +
                "half-built check in front of every person",
            worship.contains("if (eg.rafeeq.app.dawn.DawnFeature.CARD_VISIBLE) DawnAlarmCard("),
        )
    }
}
