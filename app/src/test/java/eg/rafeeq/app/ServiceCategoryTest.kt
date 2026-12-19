package eg.rafeeq.app

import eg.rafeeq.app.services.ServiceCategory
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The directory's sections (review, 19 Dec): the classifier reads a service's own words, and the review found 54
 * rows in «خدمات تانية» where 23 were real services that only differed from the rule by a definite article, a
 * hamza spelling or a plural. These are the named ones, each pinned to the section a person would look in.
 */
class ServiceCategoryTest {

    private fun catalogue(): JSONArray {
        val roots = listOf("src/main/assets/data/services.json", "app/src/main/assets/data/services.json")
        val f = roots.map { File(it) }.firstOrNull { it.isFile } ?: error("services asset not found")
        return JSONObject(f.readText()).getJSONArray("BUILTIN")
    }

    @Test
    fun theNamedServicesLandInTheirOwnSection() {
        val expected = mapOf(
            "بطاقة الرقم القومي" to "أحوال مدنية وسجل مدني",
            "القيد العائلي" to "أحوال مدنية وسجل مدني",
            "بطاقة الرقم القومي: بدل فاقد أو تالف" to "أحوال مدنية وسجل مدني",
            "تغيير محل الإقامة في البطاقة" to "أحوال مدنية وسجل مدني",
            "بطاقة التموين: بدل فاقد أو تالف، النقل، وضم الأفراد" to "مرافق وتموين",
            "استخراج أو تجديد السجل التجاري" to "عمل وشركات",
            "التقديم على عداد كهرباء كودي أو ذكي" to "مرافق وتموين",
            "أسعار البنزين والسولار والكيروسين وأنبوبة البوتاجاز" to "مرافق وتموين",
            "نقل قيد أو ملكية مركبة" to "مرور ورخص",
        )
        val rows = catalogue()
        for ((name, section) in expected) {
            val row = (0 until rows.length()).map { rows.getJSONObject(it) }.firstOrNull { it.getString("name") == name }
                ?: error("الخدمة مش في الكتالوج: " + name)
            assertEquals("قسم غلط لـ«" + name + "»", section, ServiceCategory.of(row.getString("id"), name))
        }
    }

    @Test
    fun onlyFormsAndTheNamedFewStayInOtherServices() {
        // «خدمات تانية» is the answer for a general form (the «dg-» set) and for the few rows that genuinely have no
        // section in a citizen's directory. Anything else landing there is the classifier failing, so the test names
        // the allow-list instead of accepting a count.
        val allowed = setOf(
            "الاستعلام عن الشيكات المرتدة (iScore)",
            "الاستعلام عن التقرير الائتماني (iScore)",
            "الاستعلام عن بيانات دعوى (للمحامين)",
            "الاستعلام عن رول دعوى، أو حدوث استئناف، أو مطالبات (للمحامين)",
            "تسجيل محامٍ",
            "تحديث بيانات كارنية النقابة الخاص بالمحامي",
            "طلب فتوى",
            "إقامة دعوى مدنية بتوكيل عن مدعين (للمحامين)",
        )
        val rows = catalogue()
        val strays = (0 until rows.length()).map { rows.getJSONObject(it) }
            .filter { ServiceCategory.of(it.getString("id"), it.getString("name")) == ServiceCategory.OTHER }
            .filter { row -> !row.getString("id").startsWith("dg-") && row.getString("name") !in allowed }
            .map { it.getString("name") }
        assertTrue("خدمات حقيقية وقعت في «خدمات تانية»: " + strays.joinToString(" · "), strays.isEmpty())
    }

    @Test
    fun everySectionItReturnsIsOneTheScreenCanShow() {
        // A section the order list does not know sorts to the end of the directory silently, so a section name the
        // classifier invents is a section nobody sees in its place.
        val rows = catalogue()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val section = ServiceCategory.of(row.getString("id"), row.getString("name"))
            assertTrue("قسم مش في الترتيب: " + section, section in ServiceCategory.order)
        }
    }
}
