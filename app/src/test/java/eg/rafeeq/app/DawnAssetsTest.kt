package eg.rafeeq.app.dawn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * The model and its label file are the check itself: if either is swapped, every morning becomes «مش متحقق» and
 * nothing in the code would look wrong.
 *
 * The file main measured is 5,434,517 bytes with a known digest, and the label file puts `prayer rug` on line 743 and
 * `washbasin` on line 898 - index 741 and 896 once `background` on line 1 is accounted for. Both facts are asserted
 * here, so a different EfficientNet build, a re-export with different quantisation, or a label file with one line
 * missing fails the build instead of the alarm.
 */
class DawnAssetsTest {

    private fun assetsRoot(): File {
        val roots = listOf("src/main/assets", "app/src/main/assets")
        return roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no assets root found from ${File("").absolutePath}")
    }

    private fun asset(name: String) = File(assetsRoot(), name)

    @Test fun theModelIsTheExactFileThatWasMeasured() {
        val model = asset("efficientnet_lite0_int8.tflite")
        assertTrue("the model must ship in assets: ${model.absolutePath}", model.isFile)
        assertEquals("the size main measured", 5_434_517L, model.length())
        val digest = MessageDigest.getInstance("SHA-256").digest(model.readBytes())
        val hex = digest.joinToString("") { "%02x".format(it) }
        assertEquals(
            "a different model file would change who gets through at 5am; if this is a deliberate swap, " +
                "re-measure the thresholds and update DawnThresholds with it",
            "bc2ffe19c1118de0c0c2a9088992da5589722656e0fba81421385300a4a34b16",
            hex,
        )
    }

    @Test fun theLabelFileStillPutsTheTwoClassesWhereTheIndicesPoint() {
        val lines = asset("labels.txt").readLines()
        assertEquals("1001 lines: background plus 1000 ImageNet classes", 1001, lines.size)
        assertEquals("background", lines[0].trim())
        // Index i sits on line i+2, so 741 -> line 743 and 896 -> line 898 (1-based, as a person counts them).
        assertEquals("prayer rug", lines[DawnThresholds.RUG_INDEX + 1].trim())
        assertEquals("washbasin", lines[DawnThresholds.BASIN_INDEX + 1].trim())
    }

    /** The two indices are ImageNet's own and must not drift apart from the label file. */
    @Test fun theIndicesAreTheOnesTheLabelsConfirm() {
        assertEquals(741, DawnThresholds.RUG_INDEX)
        assertEquals(896, DawnThresholds.BASIN_INDEX)
    }
}
