package eg.rafeeq.app.expenses

/**
 * Port of the typed/voice expense parser in src/utils/billCalc.js (2.10.53):
 * normalizeNumberText, parseAmountToken, extractAmount, parseSmartExpenseText.
 *
 * Category ids here are the legacy billCalc ids (food, transit, health, bills, schools, other).
 * ExpensesLog.LEGACY_CATS maps them onto the stored category ids; keep that mapping in one place.
 */
object SmartExpense {

    data class Category(val id: String, val label: String, val keywords: List<String>)

    /** billCalc.js:107-115, same order (the last entry is the fallback). */
    val CATEGORIES = listOf(
        Category(
            "food", "أكل وطلبات وسوبرماركت",
            listOf("اكل", "أكل", "طلبات", "دليفري", "مطعم", "سوبرماركت", "كارفور", "كازيون", "خضار", "فاكهة", "لبن", "عيش", "غداء", "غدا", "عشاء", "عشا", "فطار", "قهوة", "قهوه")
        ),
        Category(
            "transit", "مواصلات وبنزين وسيارة",
            listOf("مواصلات", "بنزين", "اوبر", "أوبر", "كريم", "ان درايف", "مترو", "قطار", "سوبر جيت", "تذكرة", "صيانة سيارة", "زيت", "ركنة")
        ),
        Category(
            "health", "صحة وأدوية ودكتور",
            listOf("دواء", "أدوية", "صيدلية", "دكتور", "كشف", "تحليل", "معمل", "مستشفى", "علاج", "حرارة", "تطعيم")
        ),
        Category(
            "bills", "فواتير وبيت وإنترنت",
            listOf("فاتورة", "كهرباء", "كهربا", "مياه", "ميه", "مايه", "غاز", "نت", "إنترنت", "انترنت", "موبايل", "شحن", "فودافون", "اتصالات", "وي", "اورنج", "إيجار", "ايجار", "صيانة")
        ),
        Category(
            "schools", "مدارس ودروس وأولاد",
            listOf("مدرسة", "مصروفات", "دروس", "كتب", "حضانة", "باص المدرسة", "تمارين", "نادي")
        ),
        Category(
            "other", "مصروفات متنوعة وتحويلات",
            listOf("تحويل", "إنستا باي", "انستا باي", "شراء", "هدية", "لبس", "ملابس")
        )
    )

    data class Parsed(
        val amount: Double,
        val category: String,
        val categoryLabel: String,
        val note: String,
        val raw: String
    )

    private const val AR_DIGITS = "٠١٢٣٤٥٦٧٨٩"
    private const val FA_DIGITS = "۰۱۲۳۴۵۶۷۸۹"
    private const val CURRENCY_WORD = "(?:جنيه|جنية|ج\\.م|ج\\.?م|جم|egp|le|l\\.e|pound)"
    private const val NUM = "\\d[\\d.,]*\\d|\\d"
    private val NEAR = Regex("($NUM)\\s*$CURRENCY_WORD(?![\\p{L}])|$CURRENCY_WORD\\s*($NUM)", RegexOption.IGNORE_CASE)
    private val ALL_NUMS = Regex(NUM)
    // Latin currency words need word edges: bare "le" ate the middle of "sale".
    private val NOISE = Regex("تم خصم|مبلغ|من بطاقتك|لدى|جنيه|ج\\.م|جم|\\begp\\b|\\ble\\b", RegexOption.IGNORE_CASE)
    private val SPACES = Regex("\\s+")

    /** Any script's digits to western, Arabic decimal and thousands marks to . and , */
    fun normalizeNumberText(text: String?): String {
        val out = StringBuilder()
        for (ch in (text ?: "")) {
            val ar = AR_DIGITS.indexOf(ch)
            val fa = FA_DIGITS.indexOf(ch)
            when {
                ar >= 0 -> out.append('0' + ar)
                fa >= 0 -> out.append('0' + fa)
                ch == '\u066B' -> out.append('.')
                ch == '\u066C' -> out.append(',')
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    /** One numeric token to a number. Thousands separators are not decimals. NaN when invalid. */
    fun parseAmountToken(token: String?): Double {
        val t = (token ?: "").trim()
        if (!Regex("^\\d[\\d.,]*$").matches(t)) return Double.NaN
        if (Regex("^\\d{1,3}(,\\d{3})+(\\.\\d{1,2})?$").matches(t)) return t.replace(",", "").toDoubleOrNull() ?: Double.NaN
        if (Regex("^\\d{1,3}(\\.\\d{3})+(,\\d{1,2})?$").matches(t)) {
            return t.replace(".", "").replace(',', '.').toDoubleOrNull() ?: Double.NaN
        }
        if (Regex("^\\d+([.,]\\d{1,2})?$").matches(t)) return t.replace(',', '.').toDoubleOrNull() ?: Double.NaN
        return Double.NaN
    }

    /** First amount near a currency word wins, then the first usable number in the text. */
    fun extractAmount(rawText: String?): Double? {
        val norm = normalizeNumberText(rawText)
        val candidates = mutableListOf<String>()
        NEAR.find(norm)?.let { match ->
            val first = match.groupValues.getOrNull(1).orEmpty()
            val second = match.groupValues.getOrNull(2).orEmpty()
            candidates.add(if (first.isNotEmpty()) first else second)
        }
        for (match in ALL_NUMS.findAll(norm)) candidates.add(match.value)
        for (candidate in candidates) {
            val value = parseAmountToken(candidate)
            if (!value.isNaN() && value > 0) return BudgetTotals.cents(value)
        }
        return null
    }

    /**
     * Long keywords match as substrings (مطعم inside المطعم). Short ones must be a
     * word of their own: «وي» inside طويل and «نت» inside بنطلون filed a gift and a
     * pair of trousers under bills. Arabic prefixes (ال/و/وال/بال/لل) still count.
     */
    private fun keywordMatches(lower: String, keyword: String): Boolean {
        if (keyword.length > 3) return lower.contains(keyword)
        val tokens = lower.split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }
        return tokens.any { token ->
            var t = token
            for (prefix in listOf("وال", "بال", "لل", "ال", "و")) {
                if (t.length > prefix.length && t.startsWith(prefix)) { t = t.removePrefix(prefix); break }
            }
            t == keyword || token == keyword
        }
    }

    /** billCalc.js:155-180. Null when the text is blank or holds no amount. */
    fun parse(rawText: String?): Parsed? {
        val txt = (rawText ?: "").trim()
        if (txt.isEmpty()) return null
        val normalizedDigits = normalizeNumberText(txt)
        val amount = extractAmount(txt) ?: return null
        val lower = normalizedDigits.lowercase()
        var matched = CATEGORIES.last()
        for (category in CATEGORIES) {
            if (category.keywords.any { keywordMatches(lower, it) }) {
                matched = category
                break
            }
        }
        val cleanNote = SPACES.replace(NOISE.replace(normalizedDigits, ""), " ").trim().take(60)
        return Parsed(
            amount = amount,
            category = matched.id,
            categoryLabel = matched.label,
            note = cleanNote.ifEmpty { matched.label },
            raw = txt.take(120)
        )
    }
}
