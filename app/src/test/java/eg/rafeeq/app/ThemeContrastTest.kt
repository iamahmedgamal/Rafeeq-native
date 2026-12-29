package eg.rafeeq.app

import androidx.compose.ui.graphics.Color
import eg.rafeeq.app.ui.theme.RafeeqThemes
import eg.rafeeq.app.ui.theme.cardBorder
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.failure
import eg.rafeeq.app.ui.theme.subtleText
import eg.rafeeq.app.ui.theme.withDarkWash
import eg.rafeeq.app.ui.theme.withDarkerCardBorder
import org.junit.Assert.assertEquals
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
            check(name, "danger", p.danger, p.paper, "paper")
            // dangerSoft is the delete glyph tint, a graphical object, so WCAG asks 3:1 of it, not 4.5:1 of text.
            check(name, "dangerSoft", p.dangerSoft, p.paper, "paper", min = 3.0)
            check(name, "warning", p.warning, p.paper, "paper")
            check(name, "ink-on-white", p.ink, Color.White, "card")
            check(name, "brand-on-white", p.brand, Color.White, "card")
            check(name, "danger-on-white", p.danger, Color.White, "card")
            check(name, "warning-on-white", p.warning, Color.White, "card")
            // dark surfaces: night for the page, night2 for the cards
            check(name, "paper", p.paper, p.night, "night")
            check(name, "brandLight", p.brass, p.night, "night")
            check(name, "brandLight-on-night2", p.paper, p.night2, "night2")
            check(name, "danger-dark", p.forDark().danger, p.night2, "night2")
            check(name, "dangerSoft-dark", p.forDark().dangerSoft, p.night2, "night2", min = 3.0)
            check(name, "warning-dark", p.forDark().warning, p.night2, "night2")
        }
        assertTrue("contrast under its minimum:\n$failures", failures.isEmpty())
    }

    @Test
    fun selectedBorderAndSubtleTextClearTheirFloorsInEveryTheme() {
        // Audit 2026-12-17: dark selectedBorder was brand on the nile wash at 1.55–2.56:1
        // (a chosen chip's edge needs 3:1); raw subtle is 4.37–4.44:1 on light paper, so
        // screens must take the subtleText role, which steps it to 4.5:1.
        for ((name, p) in RafeeqThemes.all) {
            val dark = p.forDark().withDarkWash()
            check(name, "selectedBorder-dark-on-wash", dark.selectedBorder, dark.mintWash, "darkWash", min = 3.0)
            check(name, "selectedBorder-dark-on-night", dark.selectedBorder, p.night, "night", min = 3.0)
            check(name, "selectedBorder-amoled", dark.selectedBorder, Color.Black, "amoled", min = 3.0)
            check(name, "subtleText-light", p.subtleText, p.paper, "paper")
            check(name, "subtleText-dark", dark.subtleText, p.night2, "night2")
        }
        assertTrue("contrast under its minimum:\n$failures", failures.isEmpty())
    }

    @Test
    fun manualProDisabledLabelStaysReadableOnItsOwnBackground() {
        // ManualProBlock paints its submit background itself (mpLine when not ready), so the shared
        // button's disabled colours never applied and the white label sat at 1.27:1 (sweep #28).
        // The label now takes mpMuted() when disabled; guard that exact pair in every theme.
        for ((name, p) in RafeeqThemes.all) {
            check(name, "pro-disabled-label", Color(0xFF40565B), p.withDarkerCardBorder().line, "line")
            check(name, "pro-disabled-label-dark", Color(0xFFC4D6D2), p.nightLine, "nightLine")
        }
        assertTrue("contrast under its minimum:\n$failures", failures.isEmpty())
    }

    @Test
    fun cardBorderIsOneStepDarkerInEveryLightTheme() {
        // Ahmed, 2026-12-15: the generated line sat at 1.17–1.24:1 on paper —
        // a card the same colour as the page with a border nobody could see.
        // One step (10% toward the theme's nile) must land every light theme
        // in the 1.35–1.50 band: visible, still a hairline, not a frame.
        for ((name, p) in RafeeqThemes.all) {
            val stepped = p.withDarkerCardBorder()
            val r = ratio(stepped.line, p.paper)
            assertTrue("$name card border ${hex(stepped.line)} on paper ${hex(p.paper)} = $r, outside 1.35–1.50", r in 1.35..1.50)
            assertEquals("$name: line and divider take the same step", stepped.line, stepped.divider)
            assertEquals("$name: cardBorder is the stepped line", p.cardBorder, stepped.line)
            // Nothing else moves, and dark keeps its own nightLine.
            assertEquals("$name: paper unchanged", p.paper, stepped.paper)
            assertEquals("$name: dark border unchanged", p.nightLine, p.forDark().withDarkerCardBorder().nightLine)
        }
    }
    @Test
    fun actionAndMaterialFallbackPairsStayReadableInAllModes() {
        for ((name, base) in RafeeqThemes.all) {
            val light = base.withDarkerCardBorder()
            val dark = base.forDark().withDarkWash()
            val amoled = base.copy(night = Color.Black, night2 = Color(0xFF0A0A0A), nightLine = Color(0xFF262626)).forDark().withDarkWash()
            for ((mode, p) in listOf("light" to light, "dark" to dark, "amoled" to amoled)) {
                val label = "$name/$mode"
                val onAccent = if (mode == "light") p.paper else p.night
                check(label, "primary", onAccent, if (mode == "light") p.brand else p.brandLight, "primary")
                check(label, "secondary", onAccent, p.brandText, "secondary")
                check(label, "tertiary", onAccent, p.goldText, "tertiary")
                check(label, "error", onAccent, p.failure, "error")
                check(label, "selected", p.selectedText, p.selectedFill, "selected")
                check(label, "disabled", p.mutedText, p.surfaceMuted, "disabled fill")
                // The disabled primary action still has to read as a control (main, 23 Dec, the vault's «فعّل القفل»
                // at 1.00:1 surface): its fill is the card's own colour on the night theme, so the edge RfButton now
                // draws is the only thing that makes the shape. It is the muted role at 75% over that fill - the same
                // value the kit passes - and it has to clear the non-text floor of 3:1 on every palette and mode.
                val disabledEdge = androidx.compose.ui.graphics.lerp(p.mutedText, p.surfaceMuted, 0.25f)
                check(label, "disabled edge", disabledEdge, p.surfaceMuted, "disabled fill", min = 3.0)
            }
        }
        assertTrue("control contrast under its minimum:\n$failures", failures.isEmpty())
    }


    /**
     * The text hierarchy, not only the contrast (review, 29 Dec 2026). [muted] is the secondary tone and [subtle]
     * the tertiary one: on a light surface the secondary is DARKER, on a dark surface it is LIGHTER, and the dark
     * palette had them the other way round, so «subtle» outranked «muted» on every night card. A contrast gate
     * cannot see this - both values pass on their own - so the ordering is asserted separately, per theme.
     */
    @Test
    fun theSecondaryToneOutranksTheTertiaryOneInEveryTheme() {
        RafeeqThemes.all.forEach { (name, light) ->
            val lightMuted = lum(light.muted)
            val lightSubtle = lum(light.subtle)
            assertTrue("$name light: muted must be darker than subtle", lightMuted < lightSubtle)

            val dark = light.forDark()
            val darkMuted = lum(dark.muted)
            val darkSubtle = lum(dark.subtle)
            assertTrue("$name dark: muted must be lighter than subtle", darkMuted > darkSubtle)
        }
    }

    /** A surface role that keeps its light value on a dark card paints pale-on-pale (review, 29 Dec 2026). */
    @Test
    fun everySurfaceRoleMovesWithTheTheme() {
        RafeeqThemes.all.forEach { (name, light) ->
            val dark = light.forDark()
            assertTrue("$name: mintWash keeps its light value on a dark card", lum(dark.mintWash) < lum(light.mintWash))
            assertTrue("$name: hairlineSoft keeps its light value on a dark card", lum(dark.hairlineSoft) < lum(light.hairlineSoft))
        }
    }
}
