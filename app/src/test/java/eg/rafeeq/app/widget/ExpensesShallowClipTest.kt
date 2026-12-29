package eg.rafeeq.app.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Main's ruling on the frames (29 Dec 2026): the 250x40 shallow expenses card cut the top of «0 ج.م» at
 * font scale 1.0 and 2.0 alike, so it was never about the font setting — the card gave the amount a slot
 * it could not fit in. The fix gives the amount a content-sized height and caps its type in dp, so the
 * font setting can never push the glyphs out of the card.
 *
 * Source guard, not a rendering test: RemoteViews cannot be measured on the JVM.
 */
class ExpensesShallowClipTest {

    private fun layout(name: String): String {
        val roots = listOf("src/main/res/layout", "app/src/main/res/layout")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no layout root found from ${File("").absolutePath}")
        return File(root, name).readText()
    }

    private fun shallow(): String = layout("rafeeq_widget_expenses_shallow.xml")

    @Test
    fun amountIsNotSqueezedIntoAWeightedZeroHeightSlot() {
        val xml = shallow()
        val main = xml.substringAfter("android:id=\"@+id/widget_exp_main\"")
            .substringBefore("/>")
        assertFalse(
            "widget_exp_main must not take a 0dp weighted slot: that is what clipped «0 ج.م» at 250x40",
            main.contains("android:layout_height=\"0dp\""),
        )
        assertTrue(
            "widget_exp_main must size to its text so the slot can never be shorter than the line",
            main.contains("android:layout_height=\"wrap_content\""),
        )
        assertTrue(
            "widget_exp_main must drop font padding; the padding above the glyphs is what got cut",
            main.contains("android:includeFontPadding=\"false\""),
        )
    }

    @Test
    fun shallowTypeIsCappedInDpSoNoFontScaleCanGrowIt() {
        val xml = shallow()
        val main = xml.substringAfter("android:id=\"@+id/widget_exp_main\"").substringBefore("/>")
        assertTrue(
            "the shallow amount's size must be a dp cap, not sp: an sp size doubles at font scale 2.0 and leaves the 40dp card",
            main.contains("android:textSize=\"18dp\""),
        )
        assertTrue(
            "the autosize ceiling must be the same dp cap",
            main.contains("android:autoSizeMaxTextSize=\"18dp\""),
        )
        assertTrue("the shallow amount is one line, not two", main.contains("android:maxLines=\"1\""))

        val add = xml.substringAfter("android:id=\"@+id/widget_exp_add\"").substringBefore("/>")
        assertTrue(
            "the + glyph is capped in dp too, so it cannot outgrow its 36dp circle",
            add.contains("android:textSize=\"22dp\""),
        )
        assertTrue(add.contains("android:autoSizeMaxTextSize=\"22dp\""))
    }
}
