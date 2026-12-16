package eg.rafeeq.app.abroad

import eg.rafeeq.app.i18n.ProTravelChrome

/** No country visa database is bundled in this snapshot. These are preparation prompts, not entry rules. */
object TravelPrep {
    enum class Purpose(val label: String) {
        TOURISM("سياحة"), WORK("شغل"), STUDY("دراسة"), VISIT("زيارة أهل أو أصحاب"), TRANSIT("ترانزيت")
    }

    data class ChecklistItem(val id: String, val title: String, val note: String)

    val checklist = listOf(
        ChecklistItem("passport", "راجع صلاحية جواز السفر", "اتأكد من شرط الصلاحية من سفارة البلد قبل الحجز."),
        ChecklistItem("visa", "اسأل عن التأشيرة", "الشروط بتختلف حسب الجنسية والغرض ومدة الإقامة."),
        ChecklistItem("ticket", "راجع تذكرة السفر والعودة", "اتأكد من شروط شركة الطيران والبلد اللي رايحها."),
        ChecklistItem("stay", "جهّز بيانات الإقامة", "عنوان الفندق أو الشخص اللي هتقيم عنده لو مطلوب."),
        ChecklistItem("insurance", "راجع التأمين الصحي للسفر", "اسأل هل التأمين مطلوب لنوع التأشيرة دي."),
        ChecklistItem("documents", "احتفظ بنسخ من ورقك", "خلي نسخة آمنة من الجواز والحجز والمستندات المهمة.")
    )

    fun cleanDestination(value: String): String = value.trim().replace(Regex("\\s+"), " ").take(60)
    fun destinationError(value: String): String? = when {
        cleanDestination(value).isEmpty() -> ProTravelChrome.tr("اكتب اسم البلد الأول")
        cleanDestination(value).length < 2 -> ProTravelChrome.tr("اسم البلد قصير جدًا")
        else -> null
    }

    /** Deliberately never claims visa-free / visa-on-arrival without verified country-specific evidence. */
    fun statusLabel(destination: String): String = if (destinationError(destination) == null)
        ProTravelChrome.tr("لازم تتأكد من سفارة البلد قبل الحجز") else ProTravelChrome.tr("اكتب وجهتك عشان نجهزلك قائمة المراجعة")
}
