package eg.rafeeq.app.cards

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قواعد تخطيط صورة الكارت — نفس قواعد الاستوديو (`cardLayout.js` + `studioCardImage.js`).
 * التست بيشتغل من غير ريندرر: القياس هنا دالة حسابية، فبنتحقق من **القواعد** (كسر
 * العنوان، ملء المساحة، مكان النص) مش من البكسلات. البكسلات في DailyCardArtGoldenDiffTest.
 *
 * القياس المستخدم: عرض النص = ٣٠ × عدد الحروف — تقريب كافٍ لاختبار القواعد.
 */
class DailyCardArtLayoutTest {

    private val measure: (String, Float) -> Float = { text, size -> text.length * size * 0.5f }
    private fun at(size: Float): (String) -> Float = { text -> measure(text, size) }

    private fun card(
        title: String = "راجع الرسم",
        body: String = "رفيق بيكتب تاريخ مراجعة كل رسم. راجعه قبل ما تدفع.",
        kind: String = "advice",
        attribution: String? = null,
    ) = DailyCard(
        id = "advice-fees-date", title = title, body = body, kind = kind,
        palette = "nile", source = "https://rafeeq-eg.pages.dev/services/", attribution = attribution,
    )

    @Test
    fun `العنوان بيتكسر متوازن من غير كلمة معلقة`() {
        // الكسر الجشع هنا بيسيب «إيدك» لوحدها في سطر؛ المتوازن بيعيد التوزيع.
        val greedy = DailyCardArt.greedyLines(at(60f), "خصوصية أسرتك في إيدك", 300f)
        assertEquals(listOf("خصوصية", "أسرتك في", "إيدك"), greedy)
        val lines = DailyCardArt.balancedLines(at(60f), "خصوصية أسرتك في إيدك", 300f)
        assertEquals(3, lines.size)
        assertTrue("آخر سطر كلمة واحدة: $lines", lines.last().trim().split(" ").size > 1)
        val widest = lines.maxOf { it.length }
        assertTrue("سطر أقصر من التلت: $lines", lines.all { it.length * 3 >= widest })
    }

    @Test
    fun `كسر جشع سليم ما بيتغيرش`() {
        val text = "خصوصية أسرتك في البيت"
        val greedy = DailyCardArt.greedyLines(at(60f), text, 400f)
        assertEquals(listOf("خصوصية أسرتك", "في البيت"), greedy)
        val balanced = DailyCardArt.balancedLines(at(60f), text, 400f)
        assertEquals(greedy, balanced)
    }

    @Test
    fun `النص بيدخل في المساحة والخط بيصغر لحد ما يدخل`() {
        val (_, target) = DailyCardArt.textBox()
        val long = "نص طويل جدا ".repeat(12).trim()
        val block = DailyCardArt.block(measure, long, DailyCardArt.width(), target, 44f, false)
        assertNotNull(block)
        assertTrue("الارتفاع ${block!!.height} أكبر من $target", block.height <= target)
        assertTrue("المقاس ${block.sizePx} خارج الحدود", block.sizePx in 18f..44f)
    }

    @Test
    fun `التخطيط كله جوه المساحة وسطر المصدر ما بيتلمسش`() {
        val layout = DailyCardArt.layoutWith({ t, s -> measure(t, s) }, { t, s -> measure(t, s) }, card())
        val (available, _) = DailyCardArt.textBox()
        assertTrue(layout.top >= DailyCardArt.TEXT_TOP)
        assertTrue(
            "النص بينزل على سطر المصدر: ${layout.top + layout.totalHeight} > ${DailyCardArt.TEXT_TOP + available}",
            layout.top + layout.totalHeight <= DailyCardArt.TEXT_TOP + available + 1f,
        )
    }

    @Test
    fun `بطاقة الآية بلا عنوان وبخط قرآني`() {
        val ayah = card(title = "آية الضحى", body = "وَلَسَوْفَ يُعْطِيكَ رَبُّكَ فَتَرْضَىٰٓ", kind = "devotional")
        assertEquals("devotional", DailyCardArt.studioKind(ayah))
        val layout = DailyCardArt.layoutWith({ t, s -> measure(t, s) }, { t, s -> measure(t, s) }, ayah)
        assertNull("الآية المفروض ملهاش عنوان فوقها", layout.title)
    }

    @Test
    fun `تصنيفات التطبيق بتتحول لتصنيفات الاستوديو`() {
        assertEquals("promo", DailyCardArt.studioKind(card(kind = "advice")))
        assertEquals("information", DailyCardArt.studioKind(card(kind = "dua")))
        assertEquals("devotional", DailyCardArt.studioKind(card(kind = "devotional")))
        assertEquals("information", DailyCardArt.studioKind(card(kind = "whatever")))
    }

    @Test
    fun `سطر المصدر المنشور بيغلب قاعدة التطبيق`() {
        assertEquals("صفحة رفيق · 23 ديسمبر 2026", DailyCardArt.footerOf(card(attribution = "صفحة رفيق · 23 ديسمبر 2026")))
        assertEquals("نصيحة من رفيق، مش حديث ولا آية", DailyCardArt.footerOf(card(attribution = null)))
    }
}
