package eg.rafeeq.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Merge guard. A lane zip carries its own copy of files this side has already fixed, so a merge can silently undo a
 * fix and every other gate stays green. Each check below is a fix that was reverted at least once by a lane round.
 * When one of these fails, the merge dropped a fix; restore it deliberately or delete the check on purpose.
 */
class MergeGuardTest {

    private fun main(file: String): String {
        val roots = listOf("src/main/java/eg/rafeeq/app/", "app/src/main/java/eg/rafeeq/app/")
        val f = roots.map { File(it + file) }.firstOrNull { it.isFile } ?: error("missing " + file)
        return f.readText()
    }

    @Test
    fun theSchoolsLaneIsWiredToTheBundledDirectory() {
        val source = main("schools/SchoolsSource.kt")
        assertTrue("BundledSchoolsSource is gone: a clean install lands on the offline state", source.contains("class BundledSchoolsSource"))
        val lane = main("lanes/SchoolsLane.kt")
        assertTrue("the lane stopped passing a real source", lane.contains("BundledSchoolsSource"))
        assertTrue("the lane stopped passing a real location", lane.contains("ProviderSchoolsLocation"))
    }

    @Test
    fun theSchoolsFilterRowsStillDedupeTheirAllChip() {
        val screen = main("schools/ui/SchoolsScreen.kt")
        assertTrue("the filter rows lost distinct(): two الكل chips come back", screen.contains(".distinct()"))
    }

    @Test
    fun thePaletteStillCarriesPerSurfaceDangerAndWarning() {
        val palettes = main("ui/theme/Palettes.kt")
        assertTrue("forDark() is gone: dark surfaces fall back to the light tokens", palettes.contains("fun forDark()"))
        assertTrue("the danger token is gone", palettes.contains("val danger: Color"))
        val theme = main("ui/theme/Theme.kt")
        assertTrue("the theme stopped applying forDark()", theme.contains("forDark()"))
    }

    @Test
    fun theShippedSchoolsAssetIsStillThere() {
        val roots = listOf("src/main/assets/data/schools.json", "app/src/main/assets/data/schools.json")
        val f = roots.map { File(it) }.firstOrNull { it.isFile }
        assertTrue("the bundled schools asset is gone", f != null && f.length() > 100_000)
    }
}
