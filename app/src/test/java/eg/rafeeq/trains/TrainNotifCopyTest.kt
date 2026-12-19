package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/**
 * The arrival notification must say the arrival word once.
 *
 * It used to say it twice: TrainTrackingService handed the notifier «وصلت {destination} — انتهت الرحلة» and the
 * notifier put its own arrival word in front (Muse's list, train_arrived.destination_title). The fix moved the
 * composition into [TrainNotifCopy]; this test holds it there, and the second test is the text search that proves
 * the doubled phrase is gone from the sources.
 */
class TrainNotifCopyTest {

    @Test
    fun theTripEndTitleSaysTheArrivalOnce() {
        val title = TrainNotifCopy.tripEndedTitle("أسوان")
        assertEquals("وصلت أسوان — انتهت الرحلة", title)
        assertEquals(1, Regex("وصلت").findAll(title).count())
    }

    @Test
    fun anIntermediateStopDoesNotClaimTheTripEnded() {
        val title = TrainNotifCopy.arrivedTitle("قنا")
        assertEquals("وصلت قنا", title)
        assertFalse("an intermediate stop must not say the trip ended", title.contains("انتهت الرحلة"))
        assertEquals(1, Regex("وصلت").findAll(title).count())
    }

    @Test
    fun noSourceSaysTheArrivalWordTwiceInARow() {
        val root = listOf("src/main/java", "app/src/main/java").map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root from ${File("").absolutePath}")
        val doubled = "وصلت" + " وصلت"
        val offenders = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { f -> f.readLines().withIndex().filter { it.value.contains(doubled) }.map { f.path to it.index + 1 } }
            .toList()
        assertEquals("the arrival word appears twice in a row at: $offenders", emptyList<Pair<String, Int>>(), offenders)
    }
}
