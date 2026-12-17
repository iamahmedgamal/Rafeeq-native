package eg.rafeeq.app.schools.ui

import eg.rafeeq.app.i18n.SchoolsChrome
import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.util.HamzaFix

/**
 * Every string the Schools screen shows, in one place, so the source-string diff against
 * docs/benchmark-spec.md is mechanical. The spec's table wins over the legacy wording wherever the
 * two differ; the lines the spec does not list are carried over from Schools.jsx 2.10.53 verbatim.
 */
object SchoolsCopy {
    // ---- spec table (docs/benchmark-spec.md, "Strings") --------------------
    const val TITLE = "دليل المدارس · رفيق"
    const val HEADING = "دليل المدارس"
    const val RESET = "الكل"

    val TYPES = listOf("مدارس خاصة لغات", "إنترناشونال (أمريكي/بريطاني)", "مدارس التكنولوجيا التطبيقية")
    val REGIONS = SchoolsLogic.REGIONS
    val STAGES = SchoolsLogic.STAGE_ORDER

    const val CARD_SECTION = "بيانات المدرسة المتاحة"
    const val CARD_FAILED = "بطاقة المدرسة ما اتجهزتش. جرّب تاني."
    const val PAGING_MORE = "فيه سجلات تانية، حمّل الدفعة التالية عشان تدخل في البحث."
    const val PAGING_END = "وصلنا لنهاية القراءة دي، والتحديث يبدأ من الأول."
    const val APPENDING = "جاري تحميل الإضافات…"

    const val WIZARD_SECTIONS = "أقسام المدارس"
    const val WIZARD_STEPS = "خطوات التقديم"
    const val WIZARD_PORTALS = "بوابات التقديم"

    fun heading(count: Int?): String = if (count == null) SchoolsChrome.tr(HEADING) else SchoolsChrome.tr(HEADING) + " ($count)"
    fun cardAddress(address: String): String = SchoolsChrome.tr("العنوان: ") + address
    fun cardFees(fees: String): String = SchoolsChrome.tr("مصروفات استرشادية: ") + fees + SchoolsChrome.tr(" · راجع المدرسة")
    fun cardPhone(phone: String): String = SchoolsChrome.tr("التليفون: ") + "\u2066" + phone + "\u2069" + SchoolsChrome.tr(" (غير مؤكد)")
    fun syncStamp(time: String): String = SchoolsChrome.tr("· آخر تحديث ") + time

    /** "<type> · <area>", either part dropped when empty. Place names go through the hamza dictionary (display only). */
    fun subtitle(type: String, area: String): String =
        listOf(type, HamzaFix.fixHamza(area) ?: area).filter { it.isNotBlank() }.joinToString(" · ")

    /** The spec's counting forms: 1 = مدرسة, 2 = مدرستين, 3-10 = مدارس, 11+ = مدرسة. */
    fun count(n: Int): String = "$n " + SchoolsChrome.tr(SchoolsLogic.schoolUnit(n))

    // ---- lines the spec does not list, legacy verbatim --------------------
    // Item 13 (2026-12-09): the directory's source name does not belong on these state lines — it lives
    // in «مصادر المعلومات».
    const val LOADING = "جاري تحميل دليل المدارس من التطبيق."
    const val SOURCE_FAILED = "دليل المدارس ما اتحمّلتش."
    const val SOURCE_FAILED_HINT = "تحديث دليل المدارس ما اكتملش. المعروض من الدليل الأساسي وآخر بيانات اتحملت، وممكن ما يشملش أحدث التعديلات. ده مش تأكيد إن مفيش مدارس أو تعديلات."
    const val SOURCE_READY = "اتحمّلت بيانات الدليل المتاحة. ده مش تحقق رسمي جديد من كل مدرسة أو مصروفاتها."
    const val NO_RESULTS = "مفيش مدارس مطابقة للبحث ده."
    const val APPEND_FAILED = "الدفعة التالية ما اتحمّلتش. السجلات السابقة ومكان الاستكمال محفوظين، جرّب نفس الدفعة تاني."
    const val RETRY = "جرّب تاني"
    const val RETRY_APPEND = "إعادة محاولة الدفعة التالية"
    const val LOAD_MORE = "عرض المزيد"
    const val SEARCH_LABEL = "ابحث في دليل المدارس"
    const val SEARCH_HINT = "ابحث باسم المدرسة أو المنطقة أو العنوان..."
    const val STAGE_ALL = "كل المراحل"
    const val TYPE_ALL = "كل أنواع المدارس"
    const val CARD_BUTTON = "معاينة بطاقة المدرسة"
    // Polish (2026-12-10): the card's close button reused RESET ("الكل") — the filter label,
    // not a close label. A card closes with «إغلاق».
    const val CLOSE = "إغلاق"
    const val NEAREST = "أقرب مدرسة لي الآن"
    const val NEAREST_BUSY = "جاري التحديد..."
    const val NEAREST_DENIED = "مش قادرين نحدد موقعك دلوقتي."
    const val NEAREST_EMPTY = "الدليل مفيهوش مدارس بإحداثيات متاحة."
    const val NEAREST_HINT = "الترتيب بالمسافة التقريبية. إحداثيات كتير من المدارس غير مؤكدة، فاتأكد من العنوان قبل ما تروح."
    const val DOCS_HEADING = "أوراق التجهيز والتنبيهات (علّم على الأوراق فقط):"
    const val FLOW_HEADING = "اختار حالتك:"
    const val STEPS_HEADING = "الخطوات:"
    const val FOOTNOTE = "المواعيد بتتغير كل سنة. راجع بوابة التقديم قبل ما تبدأ."

    fun nearestResult(name: String, km: String): String = "$name (" + SchoolsChrome.tr("{km} km", mapOf("km" to km)) + ")"
    fun nearestRemaining(remaining: Int): String = SchoolsChrome.tr(LOAD_MORE) + " ($remaining " + SchoolsChrome.tr(SchoolsLogic.schoolUnit(remaining)) + SchoolsChrome.tr(" متبقية") + ")"
}
