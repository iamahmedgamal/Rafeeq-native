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

    @Test fun alignmentTolerance() {
        assertTrue(Qibla.isAligned(136.0, 138.0))
        assertFalse(Qibla.isAligned(136.0, 145.0))
    }

    @Test fun cairoDirectionSouthEast() {
        assertEquals("جنوب شرق", Qibla.directionAr(Qibla.bearingDeg(30.0444, 31.2357)))
    }
}
