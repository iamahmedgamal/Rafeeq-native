package eg.rafeeq.app.offices.ui

import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.offices.OfficesLogic
import eg.rafeeq.app.util.HamzaFix

/**
 * Every string the Offices screen shows, in one place, so the wording diff against the legacy
 * `components/OfficesDirectory.jsx` and `components/Places.jsx` is mechanical.
 *
 * Sources rule (Ahmed): source titles and URLs live ONLY in the Profile «مصادر المعلومات» tab.
 * This screen shows only the official / more-than-one-source badge, never a source link.
 */
object OfficesCopy {
    const val TITLE = "دليل المكاتب · رفيق"
    const val HEADING = "دليل المكاتب"
    const val RESET = "الكل"

    const val LOADING = "جاري تحميل دليل المكاتب من التطبيق."
    const val SOURCE_FAILED = "دليل المكاتب ما اتحمّلتش."
    const val SOURCE_FAILED_HINT = "تحديث دليل المكاتب ما اكتملش. جرّب تاني، ولو فضلت المشكلة راجع المكتب قبل ما تروح."
    const val SOURCE_READY = "اتحمّلت بيانات الدليل المتاحة. ده مش تحقق رسمي جديد من كل مكتب."
    const val NO_RESULTS = "مفيش مكاتب مطابقة للبحث ده."
    const val RETRY = "جرّب تاني"
    const val LOAD_MORE = "عرض المزيد"
    const val SEARCH_LABEL = "ابحث في دليل المكاتب"
    const val SEARCH_HINT = "ابحث باسم المكتب أو المحافظة أو العنوان..."
    const val CAT_ALL = "كل أنواع المكاتب"
    const val GROUP_ALL = "كل المحافظات"
    const val CARD_BUTTON = "عرض بيانات المكتب"
    const val CLOSE = "إغلاق"

    const val OFFICIAL_BADGE = "مصدر رسمي"
    const val MULTI_SOURCE_BADGE = "أكتر من مصدر"

    /** The directory-wide honesty line: 970 of the 978 official coordinates verified (2026-11-30); the 4,444 directory rows carry no coordinates at all. */
    const val VERIFIED_LINE = "الإحداثيات موثّقة لـ 970 مكتب رسمي من 978 — أكّد العنوان قبل ما تروح."

    /** Dynamic form of [VERIFIED_LINE], from the rows actually loaded. */
    fun verifiedLine(verified: Int, withCoords: Int, date: String): String =
        if (verified <= 0) TransitServicesChrome.tr("الإحداثيات غير موثّقة (0 موثّق) — أكّد العنوان قبل ما تروح.")
        else TransitServicesChrome.tr(
            "الإحداثيات موثّقة لـ {v} مكتب رسمي من {w} {date}— أكّد العنوان قبل ما تروح.",
            mapOf("v" to verified, "w" to withCoords, "date" to (if (date.isNotBlank()) TransitServicesChrome.tr("(اتوثقت يوم {date}) ", mapOf("date" to date)) else "")),
        )

    /** The line under a card whose coordinates are verified, with the verification date. */
    fun verifiedCoordsLine(date: String): String =
        // Verification date is source filler — it lives in «حسابي» > «مصادر المعلومات».
        "إحداثيات موثّقة — أكّد العنوان قبل ما تروح."
    const val NO_COORDS_LINE = "مفيش موقع على الخريطة — قائمة بدون خريطة."
    const val UNVERIFIED_COORDS_LINE = "إحداثيات غير موثّقة — أكّد العنوان قبل ما تروح."
    const val OPEN_MAPS = "ابدأ المسار"

    const val NEAREST = "أقرب مكتب لي الآن"
    const val NEAREST_BUSY = "جاري التحديد..."
    const val NEAREST_DENIED = "مش قادرين نحدد موقعك دلوقتي."
    const val NEAREST_EMPTY = "الدليل مفيهوش مكاتب بإحداثيات متاحة في الشريحة دي."
    const val NEAREST_HINT = "الترتيب بالمسافة التقريبية. المكاتب اللي من غير إحداثيات مش بتدخل في الأقرب."

    const val CARD_SECTION = "بيانات المكتب المتاحة"
    const val PAGING_END = "وصلنا لنهاية القراءة دي."
    const val FOOTNOTE = "مكاتب كتير مفيش لها موقع على الخريطة، وبعضها من غير مواعيد أو تليفون. راجع المكتب قبل ما تروح."

    fun heading(count: Int?): String = if (count == null) HEADING else "$HEADING ($count)"
    // The four card labels are dictionary templates: the value is data and stays as it is, the label around it speaks
    // the interface language (Ahmed, 17 Dec 2026).
    fun cardAddress(address: String): String = TransitServicesChrome.tr("العنوان: {address}", mapOf("address" to address))
    fun cardHours(hours: String): String = TransitServicesChrome.tr("المواعيد: {hours}", mapOf("hours" to hours))
    fun cardPhone(phone: String): String = TransitServicesChrome.tr("تليفون: {phone}", mapOf("phone" to phone))
    fun cardNote(note: String): String = TransitServicesChrome.tr("ملاحظة: {note}", mapOf("note" to note))

    /** "<category label> · <governorate/area>", either part dropped when empty. Place names go through the hamza dictionary (display only). */
    fun subtitle(cat: String, group: String, area: String): String =
        listOf(OfficesLogic.catLabel(cat), HamzaFix.fixHamza(group) ?: group, HamzaFix.fixHamza(area) ?: area).filter { it.isNotBlank() }.joinToString(" · ")

    /** The counting forms: 1 = مكتب, 2 = مكتبين, 3-10 = مكاتب, 11+ = مكتب. */
    fun count(n: Int): String {
        val english = Strings.lang == "en"
        return if (english) "$n ${if (n == 1) "office" else "offices"}"
        else "$n ${OfficesLogic.officeUnit(n)}"
    }

    fun countOf(shown: Int, total: Int): String {
        val english = Strings.lang == "en"
        return if (english) "${count(shown)} of ${count(total)}"
        else "${count(shown)} من ${count(total)}"
    }

    fun nearestResult(name: String, km: String): String {
        val english = Strings.lang == "en"
        return if (english) "$name ($km km)" else "$name ($km كم)"
    }

    fun nearestRemaining(remaining: Int): String {
        val english = Strings.lang == "en"
        val unitEn = if (remaining == 1) "office" else "offices"
        // The English text was passed as the source key, so the dictionary lookup missed and the gate
        // caught it (pre-push-check: «{more} ({n} left)» not in the dictionary). tr() takes the Arabic
        // source and returns English; the English unit is passed in the value.
        return if (english) TransitServicesChrome.tr("{more} ({n} متبقية)", mapOf("more" to TransitServicesChrome.tr(LOAD_MORE), "n" to "$remaining $unitEn"))
        else TransitServicesChrome.tr("{more} ({n} متبقية)", mapOf("more" to LOAD_MORE, "n" to "$remaining ${OfficesLogic.officeUnit(remaining)}"))
    }
}
