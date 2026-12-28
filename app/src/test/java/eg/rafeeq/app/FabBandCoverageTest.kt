package eg.rafeeq.app

import eg.rafeeq.app.ui.EdgeClearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every scrolling content area that lives under the floating «اسأل رفيق» pill reserves the pill's band.
 *
 * Why this test exists (main, 28 Dec 2026): the same defect was reported on three screens in one round - the trains
 * results, «من الباب للباب», and the «حسابي» tab - and the cause was one omission, not three bugs. Until 23 Dec the
 * shell reserved the band for every screen; that day the shell stopped reserving (Ahmed: «شريط فاضي ضخم بيقص
 * المحتوى») and the clearance moved into each scroller. Screens that never got their half back ended with their last
 * row under the pill and nothing to scroll it clear - and two of them still carried a comment saying «AppHost
 * reserves the FAB band once for every screen», which is why nobody looked again.
 *
 * So the guard is not a fix for three screens: it is a rule over the whole source tree. A new screen with a
 * LazyColumn and no reserve fails here until its author either reserves the band or writes down, in [EXEMPT], why
 * the pill is not over that surface. That is the fourth-screen protection main asked for.
 */
class FabBandCoverageTest {

    /** Anything that gives a screen its own scroll: the content can then run under the pill. */
    private val scrollContainer = Regex("""LazyColumn\s*\(|LazyVerticalGrid\s*\(|verticalScroll\s*\(""")

    /**
     * The one reserve, in every spelling the tree uses: the shared helper the lists call, the frame's own padding,
     * the shell's eligibility, and the two band functions. A file that carries one of these next to its scroll
     * container has answered the question.
     */
    private val reserve = Regex(
        """floatingContentBottomPadding|contentBottomReserve|fabBandFor|FAB_BAND_DP|bottomClearance|LocalFabBandReserved""",
    )

    /**
     * Surfaces where the pill is not over the scrolling content, each with the reason. Keyed by source path so the
     * entry survives edits inside the file; the reason is required reading, because "no reserve" is only correct
     * when one of these is true.
     */
    private val EXEMPT: Map<String, String> = mapOf(
        "eg/rafeeq/app/assistant/ui/AskRafeeqSheet.kt" to
            "the assistant's own sheet: the pill is hidden for as long as it is open",
        "eg/rafeeq/app/core/CrashBanner.kt" to
            "the close-report box inside the crash banner at the top of the shell, never under the pill",
        "eg/rafeeq/app/mushaf/MushafReaderScreen.kt" to
            "full-screen reader: fabBandReserved() is false while it is open and the pill is not composed",
        "eg/rafeeq/app/pro/ui/ManualProBlock.kt" to
            "checkout: ProCheckoutVisibility.open hides the pill for the whole flow",
        "eg/rafeeq/app/profile/EditProfile.kt" to
            "inside PfSheet: a sheet window, the pill sits under it",
        "eg/rafeeq/app/profile/ProfileParts.kt" to
            "sheet body: the pill is under the sheet's own window",
        "eg/rafeeq/app/search/ui/SearchSheet.kt" to "sheet",
        "eg/rafeeq/app/ui/kit/SourcesSheet.kt" to "sheet",
        "eg/rafeeq/app/transit/ui/GoBusSeatSheet.kt" to "sheet",
        "eg/rafeeq/app/transit/ui/MetroTab.kt" to
            "the station picker sheet, bounded to 560dp inside a sheet",
        "eg/rafeeq/app/transit/ui/MetroMap.kt" to
            "the map's own search results, bounded to 220dp inside the map sheet",
        "eg/rafeeq/app/transit/ui/TransitCatalogScreens.kt" to
            "a picker list bounded to 360dp inside a form field",
        "eg/rafeeq/app/schools/ui/SchoolsScreen.kt" to
            "a picker list bounded to 320dp inside a form field",
        "eg/rafeeq/app/offices/ui/OfficesScreen.kt" to
            "a picker list bounded to 420dp inside a bottom sheet",
        "eg/rafeeq/app/tutorial/FirstRunPermissions.kt" to
            "the intro covers the pill: fabBandReserved() is false while it is open",
        "eg/rafeeq/app/tutorial/TutorialSheet.kt" to
            "the guide covers the pill: fabBandReserved() is false while it is open",
        "eg/rafeeq/app/widget/ExpenseQuickAddActivity.kt" to
            "its own activity: no shell, no tab bar, no pill",
        "eg/rafeeq/trains/EnrTrainSeatMapSheet.kt" to
            "a ModalBottomSheet: the pill is under the sheet's own window",
        "eg/rafeeq/trains/TrainsDesign.kt" to
            "the train picker list (bounded to 420dp inside a field) and the filter sheet's own column, both " +
            "inside sheet windows the pill sits under",
    )

    private fun mainRoot(): File {
        val roots = listOf("src/main/java", "app/src/main/java")
        return roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
    }

    private fun sources(): List<File> =
        mainRoot().walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()

    private fun relative(f: File): String = f.relativeTo(mainRoot()).invariantSeparatorsPath

    private fun hasScrollContainer(f: File): Boolean = scrollContainer.containsMatchIn(f.readText())

    @Test fun everyScrollingScreenReservesThePillOrSaysWhyItNeedNot() {
        val missing = mutableListOf<String>()
        for (file in sources()) {
            val path = relative(file)
            if (!hasScrollContainer(file)) continue
            if (path in EXEMPT) continue
            if (reserve.containsMatchIn(file.readText())) continue
            missing += path
        }
        assertTrue(
            "these files scroll content under the floating pill and never reserve its band. Either pad the " +
                "scroller with eg.rafeeq.app.ui.kit.floatingContentBottomPadding() - the last row has to clear " +
                "the pill at the end of the page - or add the file to EXEMPT with the reason the pill is not " +
                "over it: $missing",
            missing.isEmpty(),
        )
    }

    /** An exemption that no longer has a scroll container is a stale note that will hide the next omission. */
    @Test fun noExemptionOutlivesItsScrollContainer() {
        val stale = EXEMPT.keys.filter { path -> !hasScrollContainer(File(mainRoot(), path)) }
        assertTrue("EXEMPT names files with no scroll container any more: $stale", stale.isEmpty())
    }

    /** Every exemption states a reason, so the next person reads a decision instead of guessing at a skip. */
    @Test fun everyExemptionCarriesItsReason() {
        val empty = EXEMPT.filterValues { it.isBlank() }.keys
        assertTrue("EXEMPT entries with no reason: $empty", empty.isEmpty())
    }

    /**
     * The arithmetic the padding is there to satisfy: the last row ends above the pill, not beside it.
     *
     * Measured from the content's bottom edge, the pill occupies [FAB_GAP_DP, FAB_GAP_DP + FAB_TOUCH_DP] - its own
     * 24dp anchor plus the 48dp touch target. The reserve is FAB_BAND_DP. For no intersection the reserve must
     * cover the pill's top edge plus the 8dp clearance, which is exactly how the band is built.
     */
    @Test fun theLastRowEndsAboveThePill() {
        val pillTopFromContentBottom = EdgeClearance.FAB_GAP_DP + EdgeClearance.FAB_TOUCH_DP
        val lastRowBottomFromContentBottom = EdgeClearance.FAB_BAND_DP
        assertTrue(
            "the reserve ($lastRowBottomFromContentBottom) must end above the pill's top edge " +
                "($pillTopFromContentBottom)",
            lastRowBottomFromContentBottom > pillTopFromContentBottom,
        )
        assertEquals(
            "and the distance between them is the 8dp clearance, no more and no less",
            EdgeClearance.FAB_CLEARANCE_DP,
            lastRowBottomFromContentBottom - pillTopFromContentBottom,
            0f,
        )
    }
}
