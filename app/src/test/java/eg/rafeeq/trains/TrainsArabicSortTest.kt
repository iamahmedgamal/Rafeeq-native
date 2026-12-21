package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * ترتيب أسماء المحطات عربي حقيقي (أحمد، 21 ديسمبر 2026): شيت المحطة كان بيطلع أبوتشت · أسوان · أسيوط ·
 * الأقصر · إدفو · الإسكندرية · إسنا · إيتاي البارود — ترتيب أكواد الحروف، لا أبجدي ولا إنجليزي.
 */
class TrainsArabicSortTest {

    private fun sorted(vararg names: String) =
        names.toList().sortedWith(compareBy { TrainsDesignLogic.arabicSortKey(it) })

    @Test
    fun `ال التعريف و أ إ ا حرف واحد في الترتيب`() {
        assertEquals(
            // أبجدية عربية: ك(الإسكندرية) · ن(إسنا) · و(أسوان) · ي(أسيوط) — وده يختلف عن ترتيب المثال
            // اللي جاي في الملاحظة، لأنه مش ترتيب أبجدي حقيقي.
            listOf("أبوتشت", "إدفو", "الإسكندرية", "إسنا", "أسوان", "أسيوط", "الأقصر", "إيتاي البارود"),
            sorted("أبوتشت", "أسوان", "أسيوط", "الأقصر", "إدفو", "الإسكندرية", "إسنا", "إيتاي البارود"),
        )
    }

    @Test
    fun `ال في أول الاسم مش بتغيّر مكانه`() {
        assertEquals(
            TrainsDesignLogic.arabicSortKey("الإسكندرية"),
            TrainsDesignLogic.arabicSortKey("اسكندرية"),
        )
        // «ال» في وسط الاسم جزء منه: «ايتاي البارود» بعد «إسنا» مش قبلها.
        assertEquals(
            listOf("إسنا", "إيتاي البارود"),
            sorted("إيتاي البارود", "إسنا"),
        )
    }

    @Test
    fun `ة و ه و ى و ي و ؤ و و متساوية`() {
        assertEquals(TrainsDesignLogic.arabicSortKey("قناة"), TrainsDesignLogic.arabicSortKey("قناه"))
        assertEquals(TrainsDesignLogic.arabicSortKey("مصطفى"), TrainsDesignLogic.arabicSortKey("مصطفي"))
        assertEquals(TrainsDesignLogic.arabicSortKey("مؤ"), TrainsDesignLogic.arabicSortKey("مو"))
    }

    @Test
    fun `المسافات مش بتقطع الترتيب`() {
        assertEquals(listOf("ابوتشت", "ابو حماد"), sorted("ابو حماد", "ابوتشت"))
    }
}
