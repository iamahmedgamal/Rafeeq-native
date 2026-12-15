package eg.rafeeq.app.worship.qibla

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblaTest {
    @Test fun cairoBearingKnownAngle() {
        // Cairo 30.0444, 31.2357 -> Kaaba, known ~136.1 degrees.
        assertEquals(136.14, Qibla.bearingDeg(30.0444, 31.2357), 0.5)
    }

    @Test fun alexandriaBearing() {
        assertEquals(135.44, Qibla.bearingDeg(31.2001, 29.9187), 0.5)
    }

    @Test fun needleRelativeToHeading() {
        assertEquals(0.0, Qibla.needleDeg(136.14, 136.14), 0.001)
        assertEquals(90.0, Qibla.needleDeg(180.0, 90.0), 0.001)
        assertEquals(-90.0, Qibla.needleDeg(90.0, 180.0), 0.001)
        assertEquals(-20.0, Qibla.needleDeg(350.0, 10.0), 0.001)
    }

    @Test fun staticNeedleShowsBearingNotNorth() {
        // No sensor: the needle itself must read 135 (south-east), not 0 (north).
        assertEquals(135.0, Qibla.displayNeedleDeg(135.0, null), 0.001)
        assertEquals(45.0, Qibla.canvasAngleDeg(Qibla.displayNeedleDeg(135.0, null)), 0.001)
    }

    @Test fun needleCanvasQuadrantsAreNotMirrored() {
        // Facing north, qibla 135 is down-right on the canvas (cos +, sin +).
        val se = Math.toRadians(Qibla.canvasAngleDeg(Qibla.displayNeedleDeg(135.0, 0.0)))
        assertTrue(kotlin.math.cos(se) > 0 && kotlin.math.sin(se) > 0)
        // Facing south (180), the same qibla is up-left: turn left 45, never up-right.
        assertEquals(-45.0, Qibla.displayNeedleDeg(135.0, 180.0), 0.001)
        val nw = Math.toRadians(Qibla.canvasAngleDeg(Qibla.displayNeedleDeg(135.0, 180.0)))
        assertTrue(kotlin.math.cos(nw) < 0 && kotlin.math.sin(nw) < 0)
    }

    @Test fun alignmentTolerance() {
        assertTrue(Qibla.isAligned(136.0, 138.0))
        assertFalse(Qibla.isAligned(136.0, 145.0))
    }

    @Test fun cairoDirectionSouthEast() {
        assertEquals("جنوب شرق", Qibla.directionAr(Qibla.bearingDeg(30.0444, 31.2357)))
    }

    @Test fun smoothingSettlesInsteadOfJumping() {
        // First reading passes through; later readings move only part-way.
        assertEquals(100.0, Qibla.smoothHeadingDeg(null, 100.0), 0.001)
        val stepped = Qibla.smoothHeadingDeg(100.0, 110.0, alpha = 0.18)
        assertEquals(101.8, stepped, 0.001)
    }

    @Test fun smoothingCrossesNorthTheShortWay() {
        // 359 -> 1 must step through 0, never spin back through 180.
        val stepped = Qibla.smoothHeadingDeg(359.0, 1.0, alpha = 0.5)
        assertEquals(0.0, stepped, 0.001)
        val back = Qibla.smoothHeadingDeg(1.0, 359.0, alpha = 0.5)
        assertEquals(0.0, back, 0.001)
    }
}
