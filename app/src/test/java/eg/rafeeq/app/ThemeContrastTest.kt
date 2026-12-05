package eg.rafeeq.app

import androidx.compose.ui.graphics.Color
import eg.rafeeq.app.ui.theme.RafeeqThemes
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/**
 * WCAG 2.1 contrast gate over the theme itself. The theme is generated and shared by every screen, so a token
 * that reads badly reads badly everywhere and no single screen's render would show it as wrong. Every semantic
 * text token is measured against the surface of the palette it is painted on - paper for the light palettes,
 * night and night2 for the dark ones - and anything under 4.5:1 fails here rather than in a screenshot.
 */
class ThemeContrastTest {

    private fun lum(c: Color): Double {
        fun ch(v: Float): Double {
            val s = v.toDouble()
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }

    private fun ratio(a: Color, b: Color): Double {
        val la = lum(a); val lb = lum(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun hex(c: Color): String =
        "#%02X%02X%02X".format((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())

    private val failures = StringBuilder()

    private fun check(palette: String, token: String, fg: Color, bg: Color, surface: String, min: Double = 4.5) {
        val r = ratio(fg, bg)
        val line = "%s %s %s on %s %s = %.2f".format(palette, token, hex(fg), surface, hex(bg), r)
        if (r < min) failures.append(line).append(" (needs %.1f)".format(min)).append('\n')
    }

    @Test
    fun everySemanticTextTokenClearsFourAndAHalf() {
        for ((name, p) in RafeeqThemes.all) {
            // light surfaces: the paper, and the white card the screens paint on top of it
            check(name, "ink", p.ink, p.paper, "paper")
            check(name, "brand", p.brand, p.paper, "paper")
            check(name, "danger", p.danger(false), p.paper, "paper")
            // dangerSoft is the delete glyph tint, a graphical object, so WCAG asks 3:1 of it, not 4.5:1 of text.
            check(name, "dangerSoft", p.dangerSoft(false), p.paper, "paper", min = 3.0)
            check(name, "warning", p.warning(false), p.paper, "paper")
            check(name, "ink-on-white", p.ink, Color.White, "card")
            check(name, "brand-on-white", p.brand, Color.White, "card")
            check(name, "danger-on-white", p.danger(false), Color.White, "card")
            check(name, "warning-on-white", p.warning(false), Color.White, "card")
            // dark surfaces: night for the page, night2 for the cards
            check(name, "paper", p.paper, p.night, "night")
            check(name, "brandLight", p.brass, p.night, "night")
            check(name, "brandLight-on-night2", p.paper, p.night2, "night2")
            check(name, "danger-dark", p.danger(true), p.night2, "night2")
            check(name, "dangerSoft-dark", p.dangerSoft(true), p.night2, "night2", min = 3.0)
            check(name, "warning-dark", p.warning(true), p.night2, "night2")
        }
        assertTrue("contrast under its minimum:\n$failures", failures.isEmpty())
    }
}
