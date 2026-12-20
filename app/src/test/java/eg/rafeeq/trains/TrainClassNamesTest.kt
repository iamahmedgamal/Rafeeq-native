package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The class names the train screen prints are ENR's own, copied verbatim from `localizationMap.ar` on the coach
 * class the booking API returns. No translation of ours - the same rule as operator class names on buses.
 *
 * Why this test exists: GA 2 was labelled «درجة تانية عادية» while ENR calls it «ثالثة تهوية». The price over it
 * was correct (65 EGP, ENR's own 6500 piastres), so a rider saw the right number under the wrong class name and
 * compared the wrong class. Checked against a live Cairo-Alexandria answer on 2026-12-20.
 */
class TrainClassNamesTest {

    @Test fun classNamesAreEnrsOwn() {
        assertEquals("PRI VIP", EnrStations.classAr("PRIMUM VIP"))
        assertEquals("أولى مكيفة", EnrStations.classAr("AC 1"))
        assertEquals("ثانية مكيفة", EnrStations.classAr("AC 2"))
        assertEquals("ثالثة مكيفة", EnrStations.classAr("AC 3"))
        assertEquals("ثالثة تهوية", EnrStations.classAr("GA 2"))
    }

    @Test fun aCodeWeDoNotKnowFallsBackToTheCodeItself() {
        assertEquals("XX 9", EnrStations.classAr("XX 9"))
    }
}
