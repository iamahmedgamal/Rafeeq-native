package parity.family

import eg.rafeeq.app.family.FamilyRecords
import eg.rafeeq.app.family.GrowthEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The weight chart's geometry, from Family.jsx:618-632.
 *
 * This is the check the mirrored chart would have failed: for every adjacent pair of points, the one drawn
 * higher on the screen (smaller y) must carry the larger weight, and the label above each dot must be that
 * dot's own weight. The label row is laid out left to right in the composable so that label i sits over dot i;
 * what is testable here is that the two lists are the same list in the same order, and that the geometry
 * itself rises with the weight.
 */
class WeightChartGeometryTest {

    private fun entries(vararg values: Double) = values.mapIndexed { index, w ->
        GrowthEntry("g$index", "c1", "2026-11-${(10 + index).toString().padStart(2, '0')}", w, 55.0 + index)
    }.reversed() // stored newest first, as the store keeps them

    private fun dump(points: List<FamilyRecords.WeightPoint>): String =
        points.joinToString("\n") { "  ${it.date}  ${it.w} كجم  x=${"%.1f".format(it.x)} y=${"%.1f".format(it.y)}  label=${it.label}  day=${it.dayLabel}" }

    @Test
    fun aHeavierMeasurementIsDrawnHigherAndCarriesItsOwnLabel() {
        val points = FamilyRecords.weightChart(FamilyRecords.growthSeries(entries(4.1, 4.5, 4.8, 5.1, 5.4)))
        println("weight chart geometry:\n" + dump(points))
        assertEquals(5, points.size)
        // oldest first
        assertEquals(listOf("2026-11-10", "2026-11-11", "2026-11-12", "2026-11-13", "2026-11-14"), points.map { it.date })
        // x increases left to right
        points.zipWithNext().forEach { (a, b) -> assertTrue("x rises: ${a.x} then ${b.x}", b.x > a.x) }
        // every adjacent pair: higher on screen means heavier, and the label is that point's own weight
        points.zipWithNext().forEach { (a, b) ->
            assertTrue("heavier is higher: ${a.w} at y=${a.y}, ${b.w} at y=${b.y}", b.y < a.y)
            assertEquals(b.w.toString() + "ك", b.label)
        }
        // and the whole list is monotonic, not just adjacent pairs
        assertEquals(points.map { it.w }.sorted(), points.map { it.w })
        assertEquals(points.map { it.y }.sortedDescending(), points.map { it.y })
    }

    @Test
    fun theSmallestWeightInTheOldestSlotStillSitsLowest() {
        // The shape main saw: the numbers rising while the line fell, or the other way round.
        val points = FamilyRecords.weightChart(FamilyRecords.growthSeries(entries(5.4, 5.1, 4.8, 4.5, 4.1)))
        println("falling series:\n" + dump(points))
        points.zipWithNext().forEach { (a, b) ->
            assertTrue("lighter is lower: ${a.w} then ${b.w}", b.y > a.y)
        }
    }

    @Test
    fun gramsArePrintedBelowTwoKilos() {
        val points = FamilyRecords.weightChart(FamilyRecords.growthSeries(entries(1.2, 1.8)))
        println("grams:\n" + dump(points))
        assertEquals(listOf("1200جم", "1800جم"), points.map { it.label })
    }

    @Test
    fun oneMeasurementDrawsNothing() {
        assertTrue(FamilyRecords.weightChart(FamilyRecords.growthSeries(entries(4.2))).isEmpty())
    }

    @Test
    fun theDayLabelIsTheMonthAndDay() {
        val points = FamilyRecords.weightChart(FamilyRecords.growthSeries(entries(4.1, 4.5)))
        assertEquals(listOf("11-10", "11-11"), points.map { it.dayLabel })
    }
}
