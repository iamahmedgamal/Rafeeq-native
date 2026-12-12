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

    /** Family.jsx:341: the free-children chooser's one sentence. */
    fun freeChildPrompt(limit: Int): String =
        "اختار " + (if (limit == 1) "الطفل النشط في الباقة المجانية" else "لحد $limit أطفال نشطين") +
            ". باقي الملفات محفوظة للقراءة والتصدير والحذف."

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
