package eg.rafeeq.app.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Alexandria on the widget, and the bold that went missing (Ahmed, 27 Dec: «الخط يفضل أليكسندريا، والعريض يتصلّح —
 * ممنوع تحويل العناوين لصور»).
 *
 * The bold style names the drawn 700 face. On top of it a synthetic `textStyle="bold"` smears and clips Arabic, which
 * is why the v26 style sets textStyle back to normal; a layout that sets bold again on the same view undoes that. So
 * the rule is: the weight comes from the face, never from the flag, and no title becomes a picture.
 */
class WidgetFontTest {

    private fun res(relative: String): String {
        val roots = listOf("src/main/res", "app/src/main/res")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no res root found from ${File("").absolutePath}")
        return File(root, relative).readText()
    }

    @Test
    fun theBoldStyleNamesTheDrawnFaceAndKeepsTheFlagNormal() {
        val styles = res("values-v26/widget_styles.xml")
        val bold = styles.substringAfter("<style name=\"RafeeqWidgetTextBold\">").substringBefore("</style>")
        assertTrue("the 700 face is the weight", bold.contains("@font/alexandria_ar_700"))
        assertTrue("and no synthetic bold on top of it", bold.contains("<item name=\"android:textStyle\">normal</item>"))
        val regular = styles.substringAfter("<style name=\"RafeeqWidgetText\">").substringBefore("</style>")
        assertTrue("the body face is Alexandria 400", regular.contains("@font/alexandria_ar_400"))
    }

    @Test
    fun noWidgetLayoutPutsSyntheticBoldOnTheBoldFace() {
        val roots = listOf("src/main/res/layout", "app/src/main/res/layout")
        val dir = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no layout root found from ${File("").absolutePath}")
        val offenders = dir.listFiles().orEmpty()
            .filter { it.name.startsWith("rafeeq_widget_") && it.name.endsWith(".xml") }
            .flatMap { file ->
                Regex("<TextView[^>]*?/>", RegexOption.DOT_MATCHES_ALL).findAll(file.readText())
                    .filter { it.value.contains("style=\"@style/RafeeqWidgetTextBold\"") }
                    .filter { it.value.contains("android:textStyle=\"bold\"") }
                    .map { "${file.name}: ${it.value.substringAfter("android:id=").substringBefore(" ")}" }
            }
        assertTrue("synthetic bold on the 700 face: $offenders", offenders.isEmpty())
    }
}
