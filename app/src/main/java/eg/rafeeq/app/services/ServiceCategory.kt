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
    /** The bucket that is a real answer, not a guess: a form with no section of its own. */
    const val OTHER = "خدمات تانية"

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
        "مرافق وتموين",
        "عمل وشركات",
        OTHER,
    )

    /**
     * The words each section is read by. They are matched against a normalised text, so the rule says «رقم قومي»
     * and still finds «الرقم القومي»: the review on 19 Dec found 54 rows in «خدمات تانية», 23 of them real services
     * that only differed from the rule by a definite article («ال»), a hamza spelling or a plural.
     *
     * The order is the matching order, first hit wins, and it is not the display order: health is read before civil
     * status so «الشهادة الصحية للمقبلين على الزواج» is a health service, and utilities are read before tax so
     * «فاتورة الكهرباء» is not filed under tax on the word «فاتورة».
     */
    private val rules: List<Pair<String, List<String>>> = listOf(
        "جوازات وسفر" to listOf("passport", "جواز", "travel", "سفر", "تاشير", "visa", "هجره", "تحركات"),
        "مرور ورخص" to listOf("traffic", "driving", "رخصه", "مرور", "مركب", "تسيير", "سيار", "مخالف", "فحص فني", "ملصق"),
        "صحة" to listOf("health", "hospital", "صحي", "صحيه", "مستشفي", "علاج", "دواء", "سموم", "اسعاف", "تسمم"),
        "مرافق وتموين" to listOf("كهربا", "مياه", "غاز", "بوتاجاز", "بنزين", "سولار", "كيروسين", "وقود", "تموين", "عداد", "مرافق"),
        "ضرائب" to listOf("tax", "ضريب", "ضريبه", "قيمه مضافه", "دخل", "ممول"),
        "أحوال مدنية وسجل مدني" to listOf(
            "birth", "marriage", "divorce", "death", "ميلاد", "زواج", "طلاق", "وفاه", "احوال", "سجل مدني",
            "قومي", "عائلي", "محل الاقامه", "تجنيد", "جيش", "اعاقه", "متكامله", "وثيقه",
        ),
        "توثيق وشهر عقاري" to listOf("notary", "poa", "شهر عقاري", "توثيق", "توكيل", "عقار", "تصرفات", "تصديق", "خارجيه", "زواجيه"),
        "تأمينات" to listOf("insurance", "تامين", "معاش", "تاميني", "تكافل", "كرامه"),
        "تعليم" to listOf("school", "university", "edu", "مدرس", "جامع", "تعليم", "كليه", "ثانويه"),
        "عمل وشركات" to listOf(
            "تجاري", "شركه", "شركات", "منشاه", "مستثمرين", "gafi", "commercial", "company", "محال",
            "مزاوله", "مهاره", "كعب العمل", "تصريح العمل", "شهاده قيد", "مهنه", "عمل",
        ),
    )

    private val diacritics = Regex("[\\u064B-\\u0652\\u0670\\u0640]")
    private val separators = Regex("[^0-9a-z\\u0621-\\u064A]+")

    /**
     * The comparison form: lower case, no diacritics or tatweel, one hamza letter (أ إ آ ٱ -> ا), ى -> ي, ة -> ه,
     * and a dropped definite article on every word, so «ال» is the same word as without it. This is what makes
     * «رقم قومي» find «الرقم القومي» and «سجل مدني» find «السجل المدني».
     */
    fun norm(text: String): String {
        val folded = diacritics.replace(text.lowercase(), "")
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا')
            .replace('ى', 'ي').replace('ئ', 'ي').replace('ؤ', 'و').replace('ة', 'ه')
        return separators.split(folded)
            .filter { it.isNotEmpty() }
            .map { if (it.length > 2 && it.startsWith("ال")) it.substring(2) else it }
            .joinToString(" ")
    }

    fun of(id: String, name: String): String {
        val hay = " " + norm(id + " " + name) + " "
        // Two kinds of row really have no section in a citizen's directory, and saying so is the honest answer:
        // the court and lawyer services, and the criminal-record certificate, which is a civil-status document.
        if (hay.contains("محامين") || hay.contains("lawyer")) return OTHER
        if (hay.contains("جنائيه") || hay.contains("فيش")) return "أحوال مدنية وسجل مدني"
        for ((section, keys) in rules) {
            for (key in keys) if (hay.contains(norm(key))) return section
        }
        return OTHER
    }
}
