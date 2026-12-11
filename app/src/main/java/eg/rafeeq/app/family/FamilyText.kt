package eg.rafeeq.app.family

/**
 * utils/arPlural.js: Arabic counted nouns. 1 and 2 have their own forms, 3 to 10 the plural, 11 and up
 * the singular accusative. Digits stay Latin.
 */
object FamilyText {
    data class Forms(val zero: String? = null, val one: String, val two: String, val few: String, val many: String)

    val MEMBERS_FORMS = Forms(zero = "لا أفراد", one = "فرد واحد", two = "فردان", few = "أفراد", many = "فردًا")
    val REQUEST_TYPES_FORMS = Forms(one = "نوع طلب واحد", two = "نوعا طلب", few = "أنواع طلب", many = "نوع طلب")

    /** Family.jsx:322: the delete confirm, with the member named. Legacy's own button labels. */
    const val DELETE_TITLE = "حذف فرد من الأسرة"
    const val CONFIRM = "تأكيد"
    const val CANCEL = "إلغاء"
    fun deleteMessage(name: String): String = "هل تريد حذف " + name.trim() + " وكل بياناته؟"

    /** Family.jsx:571-573: the four re-measure options, in legacy's own wording. */
    fun remindLabel(hours: Int): String = when (hours) {
        0 -> "بدون تذكير لإعادة القياس"
        2 -> "تذكير لإعادة القياس بعد ساعتين"
        4 -> "تذكير لإعادة القياس بعد 4 ساعات"
        6 -> "تذكير لإعادة القياس بعد 6 ساعات"
        else -> "تذكير لإعادة القياس بعد $hours ساعات"
    }

    /** Family.jsx:581 and 610: the confirm-past button and the fever timeline's empty state. */
    const val CONFIRM_PAST = "أيوه، اتاخدت فعلًا"
    const val FEVER_EMPTY = "لا توجد قراءات حرارة أو جرعات مسجلة بعد لهذا الفرد"
    /** Not in legacy, which renders nothing at all: an empty list that says nothing reads as a list that failed. */
    const val LABS_EMPTY = "لا توجد تحاليل مسجلة بعد لهذا الفرد"
    /** Shown when a report photo would push the stored labs document past its budget. */
    const val LABS_PHOTO_FULL = "مساحة صور التحاليل في الجهاز قربت تخلص — احذف صورة من تحليل قديم الأول"

    /** Family.jsx:341: the free-children chooser's one sentence. */
    fun freeChildPrompt(limit: Int): String =
        "اختار " + (if (limit == 1) "الطفل النشط في الباقة المجانية" else "لحد $limit أطفال نشطين") +
            ". باقي الملفات محفوظة للقراءة والتصدير والحذف."

    /** Family.jsx:531-542: the medicine card's own lines, in legacy's wording. */
    const val SUPPLEMENT_ONGOING = "مستمر يومياً (فيتامين/مكمل)"
    const val SUPPLEMENT_STOPPED = "مكمل متوقف"
    const val STOP_SUPPLEMENT = "إيقاف المكمل"
    const val RESUME_SUPPLEMENT = "إعادة تفعيل"
    const val DOSE_RECORDED = "تسجيل جرعة"

    fun medOngoingLine(hrs: Int, taken: Int): String = "كل $hrs ساعة · تم أخذ $taken جرعة"
    fun medCourseLine(hrs: Int, days: Int, taken: Int, total: Int): String =
        "كل $hrs ساعات لمدة $days أيام ($taken من $total جرعة)"
    fun nextDoseLine(time: String): String = "الجرعة الجاية: $time"
    fun lastDoseLine(time: String): String = "آخر جرعة اتاخدت: $time"
    fun dailyDosesLine(ongoing: Boolean, day: Int, days: Int): String =
        "متابعة الجرعات اليومية · " + (if (ongoing) "اليوم $day" else "يوم $day من $days")

    /** Family.jsx:436-489: the vaccination tab's fixed copy, verbatim. */
    const val VAC_OLD_TITLE = "سجلات قديمة اتعدّل تصنيفها"
    const val VAC_OLD_HINT = "سجل قديم زي ما اتسجل"
    const val VAC_OLD_REVIEW = "راجع البنود المصحّحة تحت وعلّم عليها بنفسك."
    const val VAC_NOTICE = "تنبيه طبي: الجداول هنا استرشادية، ومواعيد الأدوية تتبع ما تسجله أنت أو يحدده الطبيب المختص. تطعيمات وزارة الصحة إجبارية ومجانية بمكاتب الصحة."
    const val VAC_MANDATORY_BADGE = "إجباري · جدول وزارة الصحة"
    const val VAC_OPTIONAL_BADGE = "اختياري"
    const val VAC_OPTIONAL_NOTE = "راجع «المعلومات الطبية والحدود» لكل بند: فيه معلومات رسمية تخص منتجات بعينها، لكن مش جدول اختياري موحّد لكل الأطفال. عنوان العمر للترتيب فقط، مش توصية. التوفر والسعر مش متحققين، والقرار حسب المنتج وسجل الطفل والطبيب."
    const val VAC_SUPPLEMENT_NOTE = "مكمّل مش تطعيم، ومش داخل في «تحديد السابقة»."
    const val VAC_NOTE_MANDATORY = "ملاحظة / مكتب الصحة / رقم التشغيلة"
    const val VAC_NOTE_OPTIONAL = "ملاحظة / فرع فاكسيرا"
    // Item 13 (2026-12-09): the vaccine source footer lived here; it is removed — sources live only in
    // «مصادر المعلومات».

    /** Family.jsx:494-521: the medicine form, label by label. */
    const val MED_ADD = "إضافة دواء أو مكمل"
    const val MED_HIDE = "إخفاء"
    const val MED_HELPER = "سجّل اسم الدواء والجرعة والفاصل والمدة كما وصفهم الطبيب أو الصيدلي. رفيق بينظم التذكيرات بس، ومش بيختار علاج أو جرعة أو مدة."
    const val MED_NAME_LABEL = "اسم الدواء"
    const val MED_NAME_PH = "اسم الدواء كما في الروشتة"
    const val MED_DOSE_LABEL = "الجرعة"
    const val MED_DOSE_PH = "الجرعة كما في الوصفة، من غير اقتراح من رفيق"
    const val MED_HRS_LABEL = "الفاصل بين التذكيرات بالساعات"
    const val MED_HRS_PH = "حسب التعليمات المسجلة عندك"
    const val MED_DAYS_LABEL = "مدة التذكير بالأيام"
    const val MED_DAYS_PH = "المدة اللي حددها الطبيب أو الصيدلي"
    const val MED_START_LABEL = "ميعاد أول تذكير"
    const val MED_OPTIONS = "خيارات إضافية (الطبيب، التشخيص، تذكير مستمر)"
    const val MED_DOCTOR_PH = "اسم الطبيب المعالج (اختياري)"
    const val MED_DIAG_PH = "سبب الزيارة أو التشخيص (اختياري)"
    const val MED_ONGOING = "تذكير مستمر بدون تاريخ انتهاء، حسب التعليمات المسجلة"
    const val MED_SAVE = "حفظ الدواء في الروشتة"

    /** Family.jsx:716: the line a guide carries once its text was edited and not yet verified. */
    const val QA_EDITED = "اتعدّلت يدويًا ولسه ما اتأكدتش"
    const val QA_EDIT_SOURCE = "مصدر التعديل"
    const val QA_EDIT_SCOPE = "المراجعة تخص النص المعدّل، والمصدر الأصلي مش تأكيد للنص الجديد."

    /**
     * The legacy wraps the date in <bdi>, which is an isolate: without it the day/month/year digits reorder
     * against the separators around them in an RTL paragraph.
     */
    fun qaEditLine(date: String): String =
        QA_EDITED + " \u00b7 " + "\u2066" + FamilyGuidesEdit.dmy(date) + "\u2069" + " \u00b7 " + QA_EDIT_SOURCE + ". " + QA_EDIT_SCOPE

    /** Where the anchor words sit inside [qaEditLine], so the link covers exactly the edit source words. */
    fun qaEditAnchor(date: String): IntRange {
        val line = qaEditLine(date)
        val start = line.indexOf(QA_EDIT_SOURCE)
        return start until (start + QA_EDIT_SOURCE.length)
    }

    fun arCount(n: Int, forms: Forms): String {
        val count = Math.abs(n)
        if (count == 0) return forms.zero ?: "0 ${forms.many}"
        if (count == 1) return forms.one
        if (count == 2) return forms.two
        val word = if (count <= 10) forms.few else forms.many
        return "$count $word"
    }
}
