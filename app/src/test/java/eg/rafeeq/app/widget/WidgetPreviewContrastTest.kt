package eg.rafeeq.app.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The picker's previews are the design's own pictures now (Claude's widget pass, 27 Dec): each previewLayout is an
 * ImageView bound to a drawn PNG, so nothing in a preview resolves a theme colour.
 *
 * That is what the 27 Dec bug needed. The launcher inflates a previewLayout with the launcher's own uiMode, so a
 * preview built from @color/widget_* paired a light card with dark-theme white text and Ahmed's picker showed three
 * light cards nobody could read. A picture cannot drift with the host's theme, and it can carry the real card.
 *
 * What this test holds: every preview is that picture, it names no theme colour and no theme drawable, and it carries
 * no text of its own (text in a preview is a fact nobody computed).
 */
class WidgetPreviewContrastTest {

    private val previews = listOf(
        "prayer" to "rafeeq_prayer_widget_info",
        "radio" to "rafeeq_widget_radio_info",
        "expenses" to "rafeeq_widget_expenses_info",
    )

    private fun resRoot(): File =
        listOf("src/main/res", "app/src/main/res").map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no res root found from ${File("").absolutePath}")

    private fun res(relative: String): String = File(resRoot(), relative).readText()

    @Test
    fun everyPreviewIsTheDesignsPictureAndNothingElse() {
        for ((kind, info) in previews) {
            val layout = res("layout/rafeeq_widget_${kind}_preview.xml")
            assertTrue("$kind: the preview draws the designed picture",
                layout.contains("@drawable/preview_widget_$kind"))
            assertFalse("$kind: a preview must not read a theme colour", layout.contains("@color/widget_"))
            assertFalse("$kind: a preview must not read a theme drawable", layout.contains("@drawable/rf_card_"))
            assertFalse("$kind: a preview carries no text of its own", layout.contains("<TextView"))
            assertTrue("$kind: the picture is in the tree",
                File(resRoot(), "drawable-nodpi/preview_widget_$kind.png").isFile)
            assertTrue("$kind: the provider info offers the same picture",
                res("xml/$info.xml").contains("@drawable/preview_widget_$kind"))
        }
    }
}
