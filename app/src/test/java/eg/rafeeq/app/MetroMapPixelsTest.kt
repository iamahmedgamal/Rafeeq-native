package eg.rafeeq.app

import eg.rafeeq.app.transit.MetroMapPixels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Native mirror of the web overlay test (tests/metroMapOverlay.test.mjs):
 * the positions transferred from web src/data/metroMapPixels.js must mark
 * every line 1/2/3 station on the drawing, place nothing the drawing does
 * not mark, and centre a marked station exactly.
 */
class MetroMapPixelsTest {
    @Test fun everyDrawnLineIsFullyMarkedAndLine4IsAbsent() {
        assertEquals(setOf("line1", "line2", "line3", "line3Branch"), MetroMapPixels.byLine.keys)
        assertEquals(35, MetroMapPixels.byLine.getValue("line1").size)
        assertEquals(20, MetroMapPixels.byLine.getValue("line2").size)
        assertEquals(29, MetroMapPixels.byLine.getValue("line3").size)
        // The line-3 branch shares its first and last station with the trunk
        // and with line 2, so only the four stations between them are new.
        assertEquals(
            listOf("التوفيقية", "وادي النيل", "جامعة الدول العربية", "بولاق الدكرور"),
            MetroMapPixels.byLine.getValue("line3Branch").map { it.first },
        )
        for (list in MetroMapPixels.byLine.values) {
            for ((name, _) in list) assertNotNull("$name has no position", MetroMapPixels.stationPixel(name))
        }
        // Line 4 is not drawn: its own stations must not be placed, while
        // interchanges drawn as part of another line keep their position.
        assertNull(MetroMapPixels.stationPixel("الفسطاط"))
        assertNull(MetroMapPixels.stationPixel("حدائق الأشجار"))
        assertNotNull(MetroMapPixels.stationPixel("السادات"))
    }

    @Test fun positionsLieInsideTheDrawing() {
        assertEquals(2676, MetroMapPixels.WIDTH)
        assertEquals(4000, MetroMapPixels.HEIGHT)
        for (list in MetroMapPixels.byLine.values) {
            for ((name, pixel) in list) {
                assertTrue("$name x", pixel.x > 0 && pixel.x < MetroMapPixels.WIDTH)
                assertTrue("$name y", pixel.y > 0 && pixel.y < MetroMapPixels.HEIGHT)
            }
        }
    }

    @Test fun transferredPointsMatchTheWebSourceExactly() {
        assertEquals(MetroMapPixels.Pixel(1279, 3245), MetroMapPixels.stationPixel("حلوان"))
        assertEquals(MetroMapPixels.Pixel(924, 1751), MetroMapPixels.stationPixel("السادات"))
        assertEquals(MetroMapPixels.Pixel(1042, 1440), MetroMapPixels.stationPixel("الشهداء"))
        assertEquals(MetroMapPixels.Pixel(2366, 313), MetroMapPixels.stationPixel("محور روض الفرج"))
        // Drawn at a different point on line 3 than on lines 1/2; the lookup
        // keeps the web overlay's last-wins spot so both surfaces agree.
        assertEquals(MetroMapPixels.Pixel(1722, 1211), MetroMapPixels.stationPixel("العتبة"))
        assertEquals(MetroMapPixels.Pixel(1730, 1126), MetroMapPixels.stationPixel("جمال عبد الناصر"))
    }

    @Test fun focusingPutsTheStationInTheMiddleOfTheView() {
        val drawnWidth = 390f
        val drawnHeight = drawnWidth * MetroMapPixels.HEIGHT / MetroMapPixels.WIDTH
        val zoom = 2.5f
        val pixel = MetroMapPixels.stationPixel("السادات")!!
        val focus = MetroMapPixels.focusOffset("السادات", drawnWidth, drawnHeight, zoom)!!
        val shownX = (pixel.x.toFloat() / MetroMapPixels.WIDTH - 0.5f) * drawnWidth * zoom + focus.first
        val shownY = (pixel.y.toFloat() / MetroMapPixels.HEIGHT - 0.5f) * drawnHeight * zoom + focus.second
        assertTrue(abs(shownX) <= 1f && abs(shownY) <= 1f)
        // A station the drawing does not mark cannot be centred.
        assertNull(MetroMapPixels.focusOffset("الفسطاط", drawnWidth, drawnHeight, zoom))
        assertNull(MetroMapPixels.focusOffset("السادات", 0f, drawnHeight, zoom))
    }
}
