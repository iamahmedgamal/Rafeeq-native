package eg.rafeeq.app.util

/**
 * Arabic hamza spelling fix for place names, ported verbatim from
 * `src/utils/arabicHamza.js` on branch `integration/dec10` (head 709b194f,
 * commit f4cb5cb8 "hamza: place names in 11 components go through one dictionary").
 *
 * A dictionary, not a rule: "الا" is correct in a large family of words
 * (الاجتماعي، الاستلام، الاتحاد، الاختبار، الاعتماد، الاستثمار), and a rule that
 * rewrote every "الا" would break them. So only a reviewed word appears here,
 * and a word that is not in the dictionary comes out exactly as it went in.
 * The dictionary was read word by word in React: 367 distinct "الا" words appear
 * in src, 217 of them are corrected here, and the rest are already correct.
 *
 * Display layer only: the data keeps its own text so the matching keys against
 * the official directory are untouched. Apply at place-name display sites
 * (stations, offices, schools, metro/LRT names), never to search keys — search
 * normalises hamza away separately (OfficesLogic.catalogSearchKey).
 */
object HamzaFix {

    /** The 217 reviewed words: misspelled form to corrected form. */
    val DICTIONARY: Map<String, String> = mapOf(
        "ابوتشت" to "أبوتشت",
        "الاباجية" to "الأباجية",
        "ادفو" to "إدفو",
        "الاباجيه" to "الأباجية",
        "اسنا" to "إسنا",
        "الابتدائى" to "الابتدائي",
        "ايتاي" to "إيتاي",
        "الابتدائيه" to "الابتدائية",
        "الابتدئي" to "الابتدائي",
        "الابتدئية" to "الابتدائية",
        "الابتداءيه" to "الابتدائية",
        "الابداع" to "الإبداع",
        "الابراج" to "الأبراج",
        "الابراهيمية" to "الإبراهيمية",
        "الابراهيميه" to "الإبراهيمية",
        "الابطال" to "الأبطال",
        "الابعاد" to "الأبعاد",
        "الابوين" to "الأبوين",
        "الابيض" to "الأبيض",
        "الاتوستراد" to "الأوتوستراد",
        "الاتوستوراد" to "الأوتوستراد",
        "الاتية" to "الآتية",
        "الاثري" to "الأثري",
        "الاثير" to "الأثير",
        "الاجازات" to "الإجازات",
        "الاجانب" to "الأجانب",
        "الاجبارية" to "الإجبارية",
        "الاجتماعى" to "الاجتماعي",
        "الاجتماعيه" to "الاجتماعية",
        "الاجراء" to "الإجراء",
        "الاجراءات" to "الإجراءات",
        "الاجمالي" to "الإجمالي",
        "الاجنبية" to "الأجنبية",
        "الاحرار" to "الأحرار",
        "الاحراز" to "الأحراز",
        "الاحسن" to "الأحسن",
        "الاحكام" to "الأحكام",
        "الاحمر" to "الأحمر",
        "الاحوال" to "الأحوال",
        "الاخبار" to "الأخبار",
        "الاخر" to "الآخر",
        "الاخرة" to "الآخرة",
        "الاخرى" to "الأخرى",
        "الاخضر" to "الأخضر",
        "الاخير" to "الأخير",
        "الادارة" to "الإدارة",
        "الاداره" to "الإدارة",
        "الادارى" to "الإداري",
        "الادارية" to "الإدارية",
        "الاداريه" to "الإدارية",
        "الادني" to "الأدنى",
        "الاذاعة" to "الإذاعة",
        "الاذان" to "الأذان",
        "الاراضي" to "الأراضي",
        "الاربعون" to "الأربعون",
        "الاربعين" to "الأربعين",
        "الاردنيه" to "الأردنية",
        "الارز" to "الأرز",
        "الارشاد" to "الإرشاد",
        "الارصاد" to "الأرصاد",
        "الارض" to "الأرض",
        "الارضى" to "الأرضي",
        "الارضيات" to "الأرضيات",
        "الارمن" to "الأرمن",
        "الاريزونا" to "الأريزونا",
        "الازبكية" to "الأزبكية",
        "الازبكيه" to "الأزبكية",
        "الازهر" to "الأزهر",
        "الازهرى" to "الأزهري",
        "الازهري" to "الأزهري",
        "الازهرية" to "الأزهرية",
        "الاساس" to "الأساس",
        "الاساسى" to "الأساسي",
        "الاساسي" to "الأساسي",
        "الاسباني" to "الإسباني",
        "الاستاذ" to "الأستاذ",
        "الاسترليني" to "الإسترليني",
        "الاستقامه" to "الاستقامة",
        "الاسراء" to "الإسراء",
        "الاسرة" to "الأسرة",
        "الاسره" to "الأسرة",
        "الاسعاف" to "الإسعاف",
        "الاسكان" to "الإسكان",
        "الاسكندرية" to "الإسكندرية",
        "الاسكندريه" to "الإسكندرية",
        "الاسلام" to "الإسلام",
        "الاسلامى" to "الإسلامي",
        "الاسلامي" to "الإسلامي",
        "الاسلامية" to "الإسلامية",
        "الاسلاميه" to "الإسلامية",
        "الاسماعلية" to "الإسماعيلية",
        "الاسماعيلية" to "الإسماعيلية",
        "الاسماعيليه" to "الإسماعيلية",
        "الاسمرات" to "الأسمرات",
        "الاسنان" to "الأسنان",
        "الاسهم" to "الأسهم",
        "الاشارة" to "الإشارة",
        "الاشاره" to "الإشارة",
        "الاشجار" to "الأشجار",
        "الاشطر" to "الأشطر",
        "الاشعاع" to "الإشعاع",
        "الاصلاح" to "الإصلاح",
        "الاضافية" to "الإضافية",
        "الاضرحة" to "الأضرحة",
        "الاطباء" to "الأطباء",
        "الاطراف" to "الأطراف",
        "الاطرش" to "الأطرش",
        "الاطفال" to "الأطفال",
        "الاطيان" to "الأطيان",
        "الاعاقة" to "الإعاقة",
        "الاعدا" to "الإعداد",
        "الاعداد" to "الإعداد",
        "الاعدادى" to "الإعدادي",
        "الاعدادي" to "الإعدادي",
        "الاعدادية" to "الإعدادية",
        "الاعداديه" to "الإعدادية",
        "الاعظم" to "الأعظم",
        "الاعلام" to "الإعلام",
        "الاعلامي" to "الإعلامي",
        "الاعلى" to "الأعلى",
        "الاعمال" to "الأعمال",
        "الاغراض" to "الأغراض",
        "الافاق" to "الآفاق",
        "الافرنج" to "الإفرنج",
        "الافغانى" to "الأفغاني",
        "الافق" to "الأفق",
        "الاقارب" to "الأقارب",
        "الاقاليم" to "الأقاليم",
        "الاقامة" to "الإقامة",
        "الاقامه" to "الإقامة",
        "الاقتصاديه" to "الاقتصادية",
        "الاقرار" to "الإقرار",
        "الاقصر" to "الأقصر",
        "الاقصي" to "الأقصى",
        "الاقل" to "الأقل",
        "الاقليمى" to "الإقليمي",
        "الاكاديمية" to "الأكاديمية",
        "الاكبر" to "الأكبر",
        "الالبان" to "الألبان",
        "الالسن" to "الألسن",
        "الالف" to "الألف",
        "الالفى" to "الألفي",
        "الالكترونى" to "الإلكتروني",
        "الالكتروني" to "الإلكتروني",
        "الالكترونية" to "الإلكترونية",
        "الالماني" to "الألماني",
        "الالمانية" to "الألمانية",
        "الالوان" to "الألوان",
        "الالى" to "الآلي",
        "الالي" to "الآلي",
        "الاليكترونية" to "الإلكترونية",
        "الاماكن" to "الأماكن",
        "الامام" to "الإمام",
        "الامان" to "الأمان",
        "امبو" to "أمبو",
        "الامديد" to "الأمديد",
        "الامر" to "الأمر",
        "الامراء" to "الأمراء",
        "الامريكان" to "الأمريكان",
        "الامريكى" to "الأمريكي",
        "الامريكي" to "الأمريكي",
        "الامريكية" to "الأمريكية",
        "الامل" to "الأمل",
        "الاملاك" to "الأملاك",
        "الامم" to "الأمم",
        "الامن" to "الأمن",
        "الامنية" to "الأمنية",
        "الامنيه" to "الأمنية",
        "الامير" to "الأمير",
        "الاميرة" to "الأميرة",
        "الاميرية" to "الأميرية",
        "الاميريه" to "الأميرية",
        "الامين" to "الأمين",
        "الاناره" to "الإنارة",
        "الانتاج" to "الإنتاج",
        "الانتاجية" to "الإنتاجية",
        "الانتاجيه" to "الإنتاجية",
        "الانترنت" to "الإنترنت",
        "الانجليزي" to "الإنجليزي",
        "الانجليزية" to "الإنجليزية",
        "الاندلس" to "الأندلس",
        "الاندلسية" to "الأندلسية",
        "الانشاء" to "الإنشاء",
        "الانشطة" to "الأنشطة",
        "الانشطه" to "الأنشطة",
        "الانصار" to "الأنصار",
        "الانصاري" to "الأنصاري",
        "الانفاق" to "الإنفاق",
        "الانفوشى" to "الأنفوشي",
        "الانوار" to "الأنوار",
        "الاهرام" to "الأهرام",
        "الاهلى" to "الأهلي",
        "الاهلي" to "الأهلي",
        "الاهلية" to "الأهلية",
        "الاهليه" to "الأهلية",
        "الاوبرا" to "الأوبرا",
        "الاوتوستراد" to "الأوتوستراد",
        "الاورام" to "الأورام",
        "الاورمان" to "الأورمان",
        "الاوروبية" to "الأوروبية",
        "الاوسط" to "الأوسط",
        "الاوسطى" to "الأوسطى",
        "الاوقاف" to "الأوقاف",
        "الاول" to "الأول",
        "الاولوية" to "الأولوية",
        "الاولى" to "الأولى",
        "الاولي" to "الأولى",
        "الاوليمبي" to "الأوليمبي",
        "الايجار" to "الإيجار",
        "الايداع" to "الإيداع",
        "الايرادات" to "الإيرادات",
        "الايرلندية" to "الأيرلندية",
        "الايسر" to "الأيسر",
        "الايطالى" to "الإيطالي",
        "الايطالي" to "الإيطالي",
        "الايمان" to "الإيمان",
        "الايواء" to "الإيواء"
    )

    private val PREFIXES = listOf("و", "ف", "ب", "ل", "ك")

    /**
     * Fixes one word, keeping a one-letter proclitic prefix (و/ف/ب/ل/ك, and a
     * second one, and the merged "للـ"). A word outside the dictionary is
     * returned unchanged.
     */
    fun fixWord(word: String): String {
        DICTIONARY[word]?.let { return it }
        // "للانشطة" is "الانشطة" with the ل of "لـ" merged into the article.
        if (word.startsWith("لل")) {
            val fixed = DICTIONARY["ال" + word.substring(2)]
            if (fixed != null) return "لل" + fixed.substring(2)
        }
        for (prefix in PREFIXES) {
            if (word.length > prefix.length + 2 && word.startsWith(prefix)) {
                val rest = word.substring(prefix.length)
                DICTIONARY[rest]?.let { return prefix + it }
                for (second in PREFIXES) {
                    if (rest.length > second.length + 2 && rest.startsWith(second)) {
                        val tail = rest.substring(second.length)
                        DICTIONARY[tail]?.let { return prefix + second + it }
                    }
                }
            }
        }
        return word
    }

    // Letters only, so the Arabic comma "،" and other punctuation stay outside
    // the word and are not looked up. The lookbehind keeps a match from starting
    // in the middle of a word.
    private val WORD_REGEX = Regex("(?<![\u0621-\u064A])([\u0621-\u064A]+)")

    /** Fixes every dictionary word in [text]; anything else passes through. */
    fun fixHamza(text: String?): String? {
        if (text.isNullOrEmpty()) return text
        return WORD_REGEX.replace(text) { fixWord(it.groupValues[1]) }
    }
}

