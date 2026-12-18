package eg.rafeeq.app.i18n

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Services Arabic-source labels (2026-12-17): researched service content stays
 * Arabic beside the English chrome, explicitly labelled per card in EN only.
 * The Arabic keys are dictionary-only — ServicesScreen gates the label on
 * Strings.lang en, so Arabic mode shows no extra text; tr() passthrough
 * in Arabic is asserted here as the second line of defence.
 */
class ServicesArabicSourceChromeTest {
    private val labels = mapOf(
        "أسماء الخدمات والمكاتب والتصنيفات — المصدر بالعربية" to "Service names, offices and categories — Source in Arabic",
        "اسم الخدمة وبيانات التقديم — المصدر بالعربية" to "Service name and how to apply — Source in Arabic",
        "تفاصيل الحالة — المصدر بالعربية" to "Case details — Source in Arabic",
        "التنبيه — المصدر بالعربية" to "Notice — Source in Arabic",
        "قائمة الأوراق — المصدر بالعربية" to "Document list — Source in Arabic",
        "خطوات التنفيذ — المصدر بالعربية" to "Steps — Source in Arabic",
        "أنواع الرسوم وقيمها — المصدر بالعربية" to "Fee types and amounts — Source in Arabic",
        "الملاحظات — المصدر بالعربية" to "Notes — Source in Arabic",
    )

    @Test fun arabicSourceLabelsTranslateInEnglishOnly() {
        val before = Strings.lang
        try {
            Strings.lang = "en"
            for ((ar, en) in labels) {
                assertEquals(en, TransitServicesChrome.en[ar])
                assertEquals(en, TransitServicesChrome.tr(ar))
            }
            Strings.lang = "ar"
            for ((ar, _) in labels) {
                assertEquals(ar, TransitServicesChrome.tr(ar))
            }
        } finally {
            Strings.lang = before
        }
    }
}
