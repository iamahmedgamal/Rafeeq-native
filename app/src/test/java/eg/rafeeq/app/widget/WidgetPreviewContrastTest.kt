package eg.rafeeq.app.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The launcher picker's previews are drawn by the launcher, with the launcher's own uiMode, so a preview that reads
 * @color/widget_* pairs a light surface with dark-theme white text: on 27 Dec Ahmed's picker showed three light cards
 * whose labels could not be read at all. The previews now carry a pinned dark surface and pinned inks, and this test
 * holds both halves - nothing theme-resolved may creep back in, and every label that carries text clears 4.5:1 on
 * the surface behind it.
 */
class WidgetPreviewContrastTest {

    private val previews = listOf(
        "rafeeq_widget_prayer_preview" to "rf_preview_prayer",
        "rafeeq_widget_radio_preview" to "rf_preview_radio",
        "rafeeq_widget_expenses_preview" to "rf_preview_expenses",
    )

    private fun resource(kind: String, name: String): String {
        val roots = listOf("src/main/res", "app/src/main/res")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no res root found from ${File("").absolutePath}")
        return File(root, "$kind/$name.xml").readText()
    }

    private fun palette(): Map<String, String> =
        Regex("<color name=\"([a-z_]+)\">(#[0-9A-Fa-f]{6})</color>")
            .findAll(resource("values", "colors_widget_preview"))
            .associate { it.groupValues[1] to it.groupValues[2] }

    private fun luminance(hex: String): Double {
        fun channel(at: Int): Double {
            val v = hex.substring(at, at + 2).toInt(16) / 255.0
            return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * channel(1) + 0.7152 * channel(3) + 0.0722 * channel(5)
    }

    private fun contrast(a: String, b: String): Double {
        val one = luminance(a)
        val two = luminance(b)
        return (maxOf(one, two) + 0.05) / (minOf(one, two) + 0.05)
    }

    @Test
    fun everyLabelInAPreviewIsReadableOnTheSurfaceBehindIt() {
        val inks = palette()
        for ((layout, surface) in previews) {
            val xml = resource("layout", layout)
            // The lighter end of the gradient is the worst case: light ink loses contrast as the ground lightens.
            val ground = Regex("android:startColor=\"(#[0-9A-Fa-f]{6})\"")
                .find(resource("drawable", surface))?.groupValues?.get(1)
                ?: error("$layout: $surface has no start colour")
            var measured = 0
            for (block in Regex("<TextView[^>]*?/>", RegexOption.DOT_MATCHES_ALL).findAll(xml)) {
                val body = block.value
                val text = Regex("android:text=\"([^\"]+)\"").find(body)?.groupValues?.get(1) ?: continue
                if (body.contains("android:visibility=\"gone\"")) continue
                val inkName = Regex("android:textColor=\"@color/([a-z_]+)\"").find(body)?.groupValues?.get(1)
                    ?: error("$layout: «$text» carries no colour")
                val ink = inks[inkName] ?: error("$layout: $inkName is not a preview colour")
                // The + and the play glyph sit on the widget's own action circle, not on the card.
                val behind = when {
                    body.contains("rafeeq_widget_action_circle_explicit_dark") -> "#BDE5D9"
                    body.contains("rafeeq_widget_add_bg") -> "#0F766E"
                    else -> ground
                }
                val ratio = contrast(ink, behind)
                assertTrue(
                    "$layout «$text»: $inkName $ink on $behind is " + "%.2f".format(ratio) + ":1, under 4.5",
                    ratio >= 4.5,
                )
                measured++
            }
            assertTrue("$layout: no label was measured", measured >= 2)
        }
    }

    @Test
    fun noPreviewTakesItsSurfaceOrItsInkFromTheHostTheme() {
        for ((layout, surface) in previews) {
            val xml = resource("layout", layout)
            assertTrue("$layout pins its own dark surface", xml.contains("@drawable/$surface"))
            assertFalse("$layout must not read a theme colour", xml.contains("@color/widget_"))
            assertFalse("$layout must not read a theme card", xml.contains("@drawable/rf_card_"))
            assertFalse("$layout must not read the theme progress", xml.contains("@drawable/rafeeq_widget_progress"))
            // The widget's real action is a circle; the preview drew a rounded square (review, 27 Dec). The prayer
            // preview has no button at all, so this holds wherever there is one.
            val hasAction = xml.contains("@+id/widget_exp_add") || xml.contains("@+id/widget_radio_btn")
            if (hasAction) {
                assertTrue("$layout draws the widget's own action circle",
                    xml.contains("@drawable/rafeeq_widget_action_circle_explicit_dark"))
            }
            assertFalse("$layout must not draw the rounded square", xml.contains("@drawable/rafeeq_widget_add_bg"))
            // The prayer strip read Fajr on the left and Isha on the right: the launcher decided the direction.
            assertTrue("$layout states its direction", xml.contains("android:layoutDirection=\"rtl\""))
        }
    }
}
