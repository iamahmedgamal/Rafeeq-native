package eg.rafeeq.app.schools.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import eg.rafeeq.app.schools.SchoolsLogic
import eg.rafeeq.app.util.HamzaFix

/**
 * Every string the Schools screen shows, in one place, so the source-string diff against
 * docs/benchmark-spec.md is mechanical. The spec's table wins over the legacy wording wherever the
 * two differ; the lines the spec does not list are carried over from Schools.jsx 2.10.53 verbatim.
 */
object SchoolsCopy {
    // ---- spec table (docs/benchmark-spec.md, "Strings") --------------------
    val TITLE: String get() = TransitServicesChrome.tr("دليل المدارس · رفيق")
    val HEADING: String get() = TransitServicesChrome.tr("دليل المدارس")
    val RESET: String get() = TransitServicesChrome.tr("الكل")

    val TYPES = listOf("مدارس خاصة لغات", "إنترناشونال (أمريكي/بريطاني)", "مدارس التكنولوجيا التطبيقية")
    val REGIONS = SchoolsLogic.REGIONS
    val STAGES = SchoolsLogic.STAGE_ORDER

    // Keep the directory’s canonical keys intact. These are only explanatory display labels.
    fun regionLabel(key: String): String = TransitServicesChrome.tr(if (key == "أخرى") "منطقة غير مؤكدة" else key)
    fun typeLabel(key: String): String = TransitServicesChrome.tr(when (key) {
        "أزهر", "أزهري", "أزهرية", "ازهر", "ازهري", "ازهرية" -> "تعليم أزهري"
        "ازهري خاص", "أزهري خاص" -> "تعليم أزهري خاص"
        "أخرى" -> "نوع غير محدد"
        "غير مؤكد" -> "نوع غير مؤكد"
        else -> TYPES.firstOrNull { SchoolsLogic.typeKey(it) == key } ?: key
    })

    val CARD_SECTION: String get() = TransitServicesChrome.tr("بيانات المدرسة المتاحة")
    val CARD_FAILED: String get() = TransitServicesChrome.tr("بطاقة المدرسة ما اتجهزتش. جرّب تاني.")
    val PAGING_MORE: String get() = TransitServicesChrome.tr("فيه سجلات تانية، حمّل الدفعة التالية عشان تدخل في البحث.")
    val PAGING_END: String get() = TransitServicesChrome.tr("وصلنا لنهاية القراءة دي، والتحديث يبدأ من الأول.")
    val APPENDING: String get() = TransitServicesChrome.tr("جارٍ تحميل الإضافات…")

    val WIZARD_SECTIONS: String get() = TransitServicesChrome.tr("أقسام المدارس")
    val WIZARD_STEPS: String get() = TransitServicesChrome.tr("خطوات التقديم")
    val WIZARD_PORTALS: String get() = TransitServicesChrome.tr("بوابات التقديم")

    fun heading(count: Int?): String = if (count == null) HEADING else "$HEADING ($count)"
    fun cardAddress(address: String): String = TransitServicesChrome.tr("العنوان: {address}", mapOf("address" to address))
    fun cardFees(fees: String): String = TransitServicesChrome.tr("مصروفات استرشادية: {fees} · راجع المدرسة", mapOf("fees" to fees))
    fun cardPhone(phone: String): String = TransitServicesChrome.tr("التليفون: {phone} — اتأكد قبل ما تروح", mapOf("phone" to "\u2066$phone\u2069"))
    fun syncStamp(time: String): String = TransitServicesChrome.tr("· آخر تحديث {time}", mapOf("time" to time))

    /** "<type> · <area>", either part dropped when empty. Place names go through the hamza dictionary (display only). */
    fun subtitle(type: String, area: String): String =
        listOf(if (type in setOf("ازهري خاص", "أزهري خاص", "ازهر", "ازهري", "ازهرية", "أزهر", "أزهري", "أزهرية")) typeLabel(type) else TransitServicesChrome.tr(type), TransitServicesChrome.tr(HamzaFix.fixHamza(area) ?: area)).filter { it.isNotBlank() }.joinToString(" · ")

    /** The spec's counting forms: 1 = مدرسة, 2 = مدرستين, 3-10 = مدارس, 11+ = مدرسة. */
    fun count(n: Int): String = "$n ${TransitServicesChrome.tr(SchoolsLogic.schoolUnit(n))}"

    // ---- lines the spec does not list, legacy verbatim --------------------
    // Item 13 (2026-12-09): the directory's source name does not belong on these state lines — it lives
    // in «مصادر المعلومات».
    val LOADING: String get() = TransitServicesChrome.tr("جارٍ تحميل دليل المدارس من التطبيق.")
    val SOURCE_FAILED: String get() = TransitServicesChrome.tr("دليل المدارس ما اتحمّلتش.")
    val SOURCE_FAILED_HINT: String get() = TransitServicesChrome.tr("تحديث دليل المدارس ما اكتملش. المعروض من الدليل الأساسي وآخر بيانات اتحملت، وممكن ما يشملش أحدث التعديلات. ده مش تأكيد إن مفيش مدارس أو تعديلات.")
    val SOURCE_READY: String get() = TransitServicesChrome.tr("اتحمّلت بيانات الدليل المتاحة. ده مش تحقق رسمي جديد من كل مدرسة أو مصروفاتها.")
    val NO_RESULTS: String get() = TransitServicesChrome.tr("مفيش مدارس مطابقة للبحث ده.")
    fun noResultsInArea(area: String): String =
        TransitServicesChrome.tr("مفيش مدارس مطابقة في {area}. جرّب منطقة تانية أو امسح البحث.", mapOf("area" to TransitServicesChrome.tr(area)))
    val APPEND_FAILED: String get() = TransitServicesChrome.tr("الدفعة التالية ما اتحمّلتش. السجلات السابقة ومكان الاستكمال محفوظين، جرّب نفس الدفعة تاني.")
    val RETRY: String get() = TransitServicesChrome.tr("جرّب تاني")
    val RETRY_APPEND: String get() = TransitServicesChrome.tr("إعادة محاولة الدفعة التالية")
    val LOAD_MORE: String get() = TransitServicesChrome.tr("عرض المزيد")
    val SEARCH_LABEL: String get() = TransitServicesChrome.tr("ابحث في دليل المدارس")
    val SEARCH_HINT: String get() = TransitServicesChrome.tr("ابحث باسم المدرسة أو المنطقة أو العنوان...")
    val STAGE_ALL: String get() = TransitServicesChrome.tr("كل المراحل")
    val TYPE_ALL: String get() = TransitServicesChrome.tr("كل أنواع المدارس")
    val CARD_BUTTON: String get() = TransitServicesChrome.tr("معاينة بطاقة المدرسة")
    // Polish (2026-12-10): the card's close button reused RESET ("الكل") — the filter label,
    // not a close label. A card closes with «إغلاق».
    val CLOSE: String get() = TransitServicesChrome.tr("إغلاق")
    val NEAREST: String get() = TransitServicesChrome.tr("أقرب مدرسة لي الآن")
    val NEAREST_BUSY: String get() = TransitServicesChrome.tr("جارٍ التحديد...")
    val NEAREST_DENIED: String get() = TransitServicesChrome.tr("مش قادرين نحدد موقعك دلوقتي.")
    val NEAREST_EMPTY: String get() = TransitServicesChrome.tr("الدليل مفيهوش مدارس بإحداثيات متاحة.")
    val NEAREST_HINT: String get() = TransitServicesChrome.tr("الترتيب بالمسافة التقريبية. إحداثيات كتير من المدارس تقريبية، فاتأكد من العنوان قبل ما تروح.")
    val DOCS_HEADING: String get() = TransitServicesChrome.tr("أوراق التجهيز والتنبيهات (علّم على الأوراق فقط):")
    val FLOW_HEADING: String get() = TransitServicesChrome.tr("اختار حالتك:")
    val STEPS_HEADING: String get() = TransitServicesChrome.tr("الخطوات:")
    val FOOTNOTE: String get() = TransitServicesChrome.tr("المواعيد بتتغير كل سنة. راجع بوابة التقديم قبل ما تبدأ.")

    fun nearestResult(name: String, km: String): String = TransitServicesChrome.tr("{name} ({km} كم)", mapOf("name" to name, "km" to km))
    fun nearestRemaining(remaining: Int): String = TransitServicesChrome.tr("{label} ({count} {unit} متبقية)", mapOf("label" to LOAD_MORE, "count" to remaining, "unit" to TransitServicesChrome.tr(SchoolsLogic.schoolUnit(remaining))))
}
