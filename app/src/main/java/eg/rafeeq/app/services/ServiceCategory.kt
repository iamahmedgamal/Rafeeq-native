package eg.rafeeq.app.services

/**
 * The directory's sections (review, 19 Dec): eight short headings, not the 83 documentation strings that grouping by
 * `source` produced — 71 of those held a single row and the headings ran to 96 characters, which is a wall of text
 * pretending to be navigation.
 *
 * The bucket comes from the service's own name and id, because the catalogue carries no category field: it is a
 * reading of the same words the row already shows, never a claim about the service. Anything unrecognised lands in
 * «خدمات تانية», which is a real answer and not a guess.
 */
object ServiceCategory {
    /** The order the sections appear in: the ones people come for first. */
    val order = listOf(
        "جوازات وسفر",
        "مرور ورخص",
        "أحوال مدنية وسجل مدني",
        "توثيق وشهر عقاري",
        "ضرائب",
        "تأمينات",
        "صحة",
        "تعليم",
        "خدمات تانية",
    )

    fun of(id: String, name: String): String {
        val hay = (id + " " + name).lowercase()
        fun has(vararg keys: String) = keys.any { hay.contains(it) }
        return when {
            has("passport", "جواز", "travel", "سفر", "تأشير", "visa") -> "جوازات وسفر"
            has("traffic", "driving", "license", "رخص", "مرور", "سيار") -> "مرور ورخص"
            has("civil", "birth", "marriage", "divorce", "death", "ميلاد", "زواج", "طلاق", "وفاة", "أحوال", "سجل مدني", "رقم قومي") -> "أحوال مدنية وسجل مدني"
            has("notary", "poa", "شهر عقاري", "توثيق", "توكيل", "عقار") -> "توثيق وشهر عقاري"
            has("tax", "ضريب", "فاتور", "قيمة مضافة") -> "ضرائب"
            has("insurance", "تأمين", "معاش") -> "تأمينات"
            has("health", "hospital", "صحي", "صحة", "مستشفى", "علاج", "دواء") -> "صحة"
            has("school", "university", "edu", "مدرس", "جامع", "تعليم", "شهاد") -> "تعليم"
            else -> "خدمات تانية"
        }
    }
}
