package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Metro fare tiers: legacy inclusive count definition, operator tier names
 * (9/16/23/39 stations), and the line-1/2 fare caution. Boundaries are the
 * whole point — 16 vs 17 is the 12 vs 15 EGP step (Maadi → Stadium = 17).
 */
class MetroFareTest {

    @Test
    fun fareBoundariesMatchLegacyThresholds() {
        assertEquals(10, MetroFare.fareForCount(2))
        assertEquals(10, MetroFare.fareForCount(9))
        assertEquals(12, MetroFare.fareForCount(10))
        assertEquals(12, MetroFare.fareForCount(16))
        assertEquals(15, MetroFare.fareForCount(17))
        assertEquals(15, MetroFare.fareForCount(23))
        assertEquals(20, MetroFare.fareForCount(24))
        assertEquals(20, MetroFare.fareForCount(39))
        // Longer than the top tier's name still prices at the top tier (legacy).
        assertEquals(20, MetroFare.fareForCount(40))
    }

    @Test
    fun tierLabelsUseOperatorStationNames() {
        assertEquals("شريحة 9 محطات", MetroFare.tierLabel(9))
        assertEquals("شريحة 16 محطة", MetroFare.tierLabel(16))
        assertEquals("شريحة 23 محطة", MetroFare.tierLabel(17))
        assertEquals("شريحة 23 محطة", MetroFare.tierLabel(23))
        // Top tier is named «39 محطة», never «أكتر من 23».
        assertEquals("شريحة 39 محطة", MetroFare.tierLabel(24))
        assertEquals("شريحة 39 محطة", MetroFare.tierLabel(39))
        assertEquals("شريحة 39 محطة", MetroFare.tierLabel(45))
    }

    @Test
    fun tiersLineNamesAllFourTiers() {
        assertTrue(MetroFare.TIERS_LINE.contains("9 محطات 10 ج"))
        assertTrue(MetroFare.TIERS_LINE.contains("16 محطة 12 ج"))
        assertTrue(MetroFare.TIERS_LINE.contains("23 محطة 15 ج"))
        assertTrue(MetroFare.TIERS_LINE.contains("39 محطة 20 ج"))
    }

    @Test
    fun cautionOnlyWhenRouteTouchesLine1OrLine2() {
        assertTrue(MetroFare.needsFareCaution(listOf("line1")))
        assertTrue(MetroFare.needsFareCaution(listOf("line2")))
        assertTrue(MetroFare.needsFareCaution(listOf("line1", "line3")))
        assertTrue(MetroFare.needsFareCaution(listOf("line3", "line2")))
        // Line-3-only routes show the documented tiers as-is.
        assertFalse(MetroFare.needsFareCaution(listOf("line3")))
        assertFalse(MetroFare.needsFareCaution(listOf("line3", "line3")))
        // Line 4 carries its own planning warning; no fare caution on top.
        assertFalse(MetroFare.needsFareCaution(listOf("line4")))
        assertFalse(MetroFare.needsFareCaution(emptyList()))
        assertFalse(MetroFare.needsFareCaution(listOf(null)))
    }
}
