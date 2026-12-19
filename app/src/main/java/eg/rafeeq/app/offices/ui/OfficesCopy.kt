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
 * This screen shows only the source badge (official / more than one source / unofficial), never a source link.
 */
object OfficesCopy {
    val TITLE: String get() = TransitServicesChrome.tr("دليل المكاتب · رفيق")
    val HEADING: String get() = TransitServicesChrome.tr("دليل المكاتب")
    val RESET: String get() = TransitServicesChrome.tr("الكل")

    val LOADING: String get() = TransitServicesChrome.tr("جاري تحميل دليل المكاتب من التطبيق.")
    val SOURCE_FAILED: String get() = TransitServicesChrome.tr("دليل المكاتب ما اتحمّلتش.")
    val SOURCE_FAILED_HINT: String get() = TransitServicesChrome.tr("تحديث دليل المكاتب ما اكتملش. جرّب تاني، ولو فضلت المشكلة راجع المكتب قبل ما تروح.")
    val SOURCE_READY: String get() = TransitServicesChrome.tr("اتحمّلت بيانات الدليل المتاحة. ده مش تحقق رسمي جديد من كل مكتب.")
    val NO_RESULTS: String get() = TransitServicesChrome.tr("مفيش مكاتب مطابقة للبحث ده.")
    val RETRY: String get() = TransitServicesChrome.tr("جرّب تاني")
    val LOAD_MORE: String get() = TransitServicesChrome.tr("عرض المزيد")
    val SEARCH_LABEL: String get() = TransitServicesChrome.tr("ابحث في دليل المكاتب")
    val SEARCH_HINT: String get() = TransitServicesChrome.tr("ابحث باسم المكتب أو المحافظة أو العنوان...")
    val CAT_ALL: String get() = TransitServicesChrome.tr("كل أنواع المكاتب")
    val GROUP_ALL: String get() = TransitServicesChrome.tr("كل المحافظات")
    val CARD_BUTTON: String get() = TransitServicesChrome.tr("عرض بيانات المكتب")
    val CLOSE: String get() = TransitServicesChrome.tr("إغلاق")

    val OFFICIAL_BADGE: String get() = TransitServicesChrome.tr("مصدر رسمي")
    val MULTI_SOURCE_BADGE: String get() = TransitServicesChrome.tr("أكتر من مصدر")
    val UNOFFICIAL_BADGE: String get() = TransitServicesChrome.tr("غير رسمي")

    /** The directory-wide honesty line: 970 of the 978 official coordinates verified (2026-11-30); the 4,444 directory rows carry no coordinates at all. */
    val VERIFIED_LINE: String get() = TransitServicesChrome.tr("الإحداثيات موثّقة لـ 970 مكتب رسمي من 978 — أكّد العنوان قبل ما تروح.")

    /** Dynamic form of [VERIFIED_LINE], from the rows actually loaded. */
    fun verifiedLine(verified: Int, withCoords: Int, date: String): String =
        if (verified <= 0 || withCoords <= 0) TransitServicesChrome.tr("الإحداثيات غير موثّقة (0 موثّق) — أكّد العنوان قبل ما تروح.")
        else TransitServicesChrome.tr(
            "الإحداثيات موثّقة لـ {v} مكتب رسمي من {w} {date}— أكّد العنوان قبل ما تروح.",
            mapOf(
                // Never print more verified than there are coordinates.
                "v" to minOf(verified, withCoords), "w" to withCoords,
                "date" to if (date.isNotBlank()) TransitServicesChrome.tr("(اتوثقت يوم {date}) ", mapOf("date" to date)) else ""
            )
        )

    /** The line under a card whose coordinates are verified, with the verification date. */
    fun verifiedCoordsLine(date: String): String =
        // Verification date is source filler — it lives in «حسابي» > «مصادر المعلومات».
        TransitServicesChrome.tr("إحداثيات موثّقة — أكّد العنوان قبل ما تروح.")
    val NO_COORDS_LINE: String get() = TransitServicesChrome.tr("مفيش موقع على الخريطة — قائمة بدون خريطة.")
    val UNVERIFIED_COORDS_LINE: String get() = TransitServicesChrome.tr("إحداثيات غير موثّقة — أكّد العنوان قبل ما تروح.")
    val OPEN_MAPS: String get() = TransitServicesChrome.tr("ابدأ المسار")

    val NEAREST: String get() = TransitServicesChrome.tr("أقرب مكتب لي الآن")
    val NEAREST_BUSY: String get() = TransitServicesChrome.tr("جاري التحديد...")
    val NEAREST_DENIED: String get() = TransitServicesChrome.tr("مش قادرين نحدد موقعك دلوقتي.")
    val NEAREST_EMPTY: String get() = TransitServicesChrome.tr("الدليل مفيهوش مكاتب بإحداثيات متاحة في الشريحة دي.")
    val NEAREST_HINT: String get() = TransitServicesChrome.tr("الترتيب بالمسافة التقريبية. المكاتب اللي من غير إحداثيات مش بتدخل في الأقرب.")

    val CARD_SECTION: String get() = TransitServicesChrome.tr("بيانات المكتب المتاحة")
    val PAGING_END: String get() = TransitServicesChrome.tr("وصلنا لنهاية القراءة دي.")
    val FOOTNOTE: String get() = TransitServicesChrome.tr("مكاتب كتير مفيش لها موقع على الخريطة، وبعضها من غير مواعيد أو تليفون. راجع المكتب قبل ما تروح.")

    fun heading(count: Int?): String = if (count == null) HEADING else "$HEADING ($count)"
    // The four card labels are dictionary templates: the value is data and stays as it is, the label around it speaks
    // the interface language (Ahmed, 17 Dec 2026).
    fun cardAddress(address: String): String = TransitServicesChrome.tr("العنوان: {address}", mapOf("address" to address))
    fun cardHours(hours: String): String = TransitServicesChrome.tr("المواعيد: {hours}", mapOf("hours" to hours))
    fun cardPhone(phone: String): String = TransitServicesChrome.tr("تليفون: {phone}", mapOf("phone" to "\u2066$phone\u2069"))
    fun cardNote(note: String): String = TransitServicesChrome.tr("ملاحظة: {note}", mapOf("note" to note))

    /** "<category label> · <governorate/area>", either part dropped when empty. Place names go through the hamza dictionary (display only). */
    fun subtitle(cat: String, group: String, area: String): String =
        listOf(TransitServicesChrome.tr(OfficesLogic.catLabel(cat)), HamzaFix.fixHamza(group) ?: group, HamzaFix.fixHamza(area) ?: area).filter { it.isNotBlank() }.joinToString(" · ")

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
        return if (english) TransitServicesChrome.tr("{more} ({n} متبقية)", mapOf("more" to TransitServicesChrome.tr(LOAD_MORE), "n" to "$remaining $unitEn"))
        else TransitServicesChrome.tr("{more} ({n} متبقية)", mapOf("more" to LOAD_MORE, "n" to "$remaining ${OfficesLogic.officeUnit(remaining)}"))
    }
}
