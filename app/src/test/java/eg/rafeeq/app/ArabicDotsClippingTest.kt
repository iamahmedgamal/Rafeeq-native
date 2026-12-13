package eg.rafeeq.app

import androidx.compose.ui.text.style.LineHeightStyle
import eg.rafeeq.app.ui.theme.RafeeqLineHeightStyle
import eg.rafeeq.app.ui.theme.RafeeqPlatformTextStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 390dp home screenshot on accb973b rendered «الأقسام الرئيسية» as
 * «الامسام الرئيسيه»: every dot and hamza above a letter was clipped
 * («بطاقة», «الخزنة», «أهدافك» lost theirs too), while the strings in code
 * were correct. Material3's default drops font padding and trims the line
 * box; Rafeeq's typography must keep both so Alexandria's marks survive.
 */
class ArabicDotsClippingTest {

    @Test
    fun `font padding stays on so Arabic dots and hamzas are not clipped`() {
        assertTrue(
            "includeFontPadding must stay true or ق/ة/ئ dots and أ hamza clip",
            RafeeqPlatformTextStyle.includeFontPadding,
        )
    }

    @Test
    fun `the line box is never trimmed`() {
        assertEquals(LineHeightStyle.Trim.None, RafeeqLineHeightStyle.trim)
    }
}
