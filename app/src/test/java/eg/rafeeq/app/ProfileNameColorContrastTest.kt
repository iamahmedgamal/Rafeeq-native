package eg.rafeeq.app

import androidx.compose.ui.graphics.Color
import eg.rafeeq.app.ui.theme.RafeeqThemes
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class ProfileNameColorContrastTest {
    private fun luminance(c: Color): Double {
        fun ch(v: Float): Double = v.toDouble().let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }

    private fun ratio(a: Color, b: Color): Double {
        val la = luminance(a); val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    @Test fun nameColorLabelUsesReadableInkInsteadOfAccentAcrossPalettes() {
        for ((name, p) in RafeeqThemes.all) {
            val dark = p.forDark()
            val pairs = listOf(
                Triple("light", p.muted, p.paper),
                Triple("dark", dark.subtle, p.night),
                Triple("amoled", dark.subtle, Color.Black),
                Triple("selected", Color.White, p.brand),
            )
            for ((mode, ink, fill) in pairs) {
                val contrast = ratio(ink, fill)
                assertTrue("$name/$mode: $contrast should clear 4.5:1", contrast >= 4.5)
            }
        }
    }
}
