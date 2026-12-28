package eg.rafeeq.app.product

import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.search.*
import eg.rafeeq.app.i18n.Strings
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal fun words(ar: String, en: String) = if (Strings.lang == "en") en else ar
internal data class EntryDraft(val amount: String, val category: String, val note: String)
internal object Everyday {
    private val pattern = Regex("""^(?:(?:سجل|ضيف|اضف|صرفت|add|spent|log)\s+)?(?:مصروف\s+)?([0-9]{1,8}(?:[.٫][0-9]{1,2})?)\s+(?:(?:جنيه|ج\.م|egp)\s+)?(.{1,80})$""")
    private val categories = listOf(
        "transport" to "بنزين مواصلات مترو تاكسي اوبر قطار باص اتوبيس fuel taxi transport metro",
        "food" to "غدا غداء فطار عشا اكل قهوه مطعم وجبه food lunch dinner breakfast coffee",
        "home" to "فاتوره كهربا مياه غاز النت انترنت ايجار rent internet electricity bill",
        "health" to "دوا دواء صيدليه كشف pharmacy medicine",
        "kids" to "حضانه مدرسه school nursery",
        "shopping" to "ملابس لبس تسوق shopping",
        "fun" to "سينما خروجه cinema"
    ).map { (id, list) -> id to SearchIndex.norm(list).split(' ').toSet() }

    fun draft(raw: String, explicit: Boolean = false): EntryDraft? {
        val clean = raw.trim().map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("")
            .replace(Regex("[\u064B-\u065F\u0640]"), "").replace('أ','ا').replace('إ','ا')
        val input = clean.lowercase(java.util.Locale.ROOT)
        if (explicit && input.substringBefore(' ') !in setOf("سجل","ضيف","اضف","صرفت","spent","add","log")) return null
        val m = pattern.matchEntire(input) ?: return null
        val amount = m.groupValues[1].replace('٫','.')
        val value = amount.toDoubleOrNull() ?: return null
        if (value <= 0 || value > ExpensesLog.MAX_AMOUNT) return null
        val note = clean.takeLast(m.groupValues[2].length).trim()
        if (note.none { it.isLetter() } || note.any { it.isDigit() } || note.lowercase() in setOf("جنيه","ج.م","egp")) return null
        val tokens = SearchIndex.norm(note).split(" ")
        val category = categories.firstOrNull { (_, names) -> tokens.any { it in names } }?.first ?: "other"
        return EntryDraft(amount, category, note)
    }

    fun allowance(remaining: Double, today: String, end: String): Double? {
        val days = ChronoUnit.DAYS.between(LocalDate.parse(today), LocalDate.parse(end))
        if (!remaining.isFinite() || remaining < 0 || days <= 0) return null
        return java.math.BigDecimal.valueOf(remaining).divide(java.math.BigDecimal.valueOf(days), 2, java.math.RoundingMode.DOWN).toDouble()
    }

    data class Change(val category: String, val delta: Double)
    fun comparison(rows: List<ExpensesLog.Expense>, period: ExpensesLog.Period, today: String): Change? {
        val start = LocalDate.parse(period.start)
        val previous = start.minusMonths(1)
        val days = minOf(ChronoUnit.DAYS.between(start, LocalDate.parse(today)) + 1, ChronoUnit.DAYS.between(previous, start))
        if (days <= 0) return null
        fun totals(day: LocalDate) = ExpensesLog.summarize(rows, ExpensesLog.Period(day.toString(), day.plusDays(days).toString(), period.startDay), today).cats.associate { it.id to it.total }
        val a = totals(previous)
        val b = totals(start)
        if (a.isEmpty() || b.isEmpty()) return null
        return (a.keys + b.keys).map { Change(it, ExpensesLog.cents((b[it] ?: 0.0) - (a[it] ?: 0.0))) }
            .filter { it.delta != 0.0 }.maxByOrNull { kotlin.math.abs(it.delta) }
    }
    fun changeText(label: String, amount: Double): String {
        val money = ExpensesLog.fmtMoney(kotlin.math.abs(amount))
        return if (amount > 0) words("صرفت على $label أكتر بـ $money ج.م مقارنة بنفس عدد الأيام من أول الفترة اللي فاتت.", "You spent EGP $money more on $label than at this point last period.")
        else words("صرفت على $label أقل بـ $money ج.م مقارنة بنفس عدد الأيام من أول الفترة اللي فاتت.", "You spent EGP $money less on $label than at this point last period.")
    }
    fun perDay(amount: Double): String {
        val money = ExpensesLog.fmtMoney(amount)
        return words("لو وزّعت الباقي من النهارده، ليك $money ج.م في اليوم.", "From today, that leaves EGP $money per day.")
    }
    val quick get() = words("اكتب المصروف مرة واحدة", "Quick entry")
    val example get() = words("مثلاً 150 بنزين", "e.g. 150 fuel")
    val review get() = words("راجع قبل الحفظ", "Review before saving")
    val openGuide get() = words("افتح الخدمة", "Open service")
    val cancel get() = words("إلغاء", "Cancel")
    val save get() = words("سجّل المصروف", "Save expense")
    val failed get() = words("المصروف ما اتحفظش. راجع السجل وجرب تاني.", "Expense not saved. Check your log and retry.")
    val saved get() = words("المصروف اتحفظ على الجهاز.", "Expense saved on this device.")
}

internal object QuickFind {
    private val prayers = listOf(
        Triple("Fajr","الفجر","fajr"), Triple("Dhuhr","الظهر","dhuhr"),
        Triple("Asr","العصر","asr"), Triple("Maghrib","المغرب","maghrib"), Triple("Isha","العشاء","isha")
    )
    fun matchesTrain(term: String, number: String, vararg names: String): Boolean =
        if (term.all { it.isDigit() }) SearchIndex.norm(number) == term
        else names.any { SearchIndex.norm(it).contains(term) }

    fun enrich(base: SearchResult, items: List<SearchItem>, disabled: Set<String>,
               spending: String?, times: Map<String, String>): SearchResult {
        val q = SearchIndex.norm(base.query)
        if (q.isBlank()) return base
        val hits = mutableListOf<SearchItem>()
        fun add(target: String, title: String, detail: String = "") {
            if (target.substringBefore(':') !in disabled) hits += SearchItem("", title, detail, target)
        }
        val number = q.removePrefix("قطار ").removePrefix("train ").removePrefix("رقم ")
        if (number.matches(Regex("[0-9]{1,5}"))) {
            add("transit:trains:$number", words("دور على قطار $number", "Find train $number"),
                words("اختار محطتين وتاريخ عشان تتأكد من الرحلة", "Choose stations and date to check the schedule"))
        }
        if (Regex("صرف[تن]|مصروفات|مصاريف|spent|expenses").containsMatchIn(q)) {
            add("expenses", words("مصروفات النهارده", "Spent today"),
                spending?.ifBlank { words("لسه مفيش مصروفات", "Nothing recorded") }
                    ?: words("افتح السجل للمراجعة", "Check your log"))
        }
        if (Regex("فين وقفت|وقفت فين|كمل قرا|اخر صفحه|resume reading").containsMatchIn(q))
            add("worship:resume", words("كمّل قراءة القرآن", "Resume reading"))
        if (Regex("اسافر|سفر الي|travel to|ازاي اروح|اروح ازاي").containsMatchIn(q))
            add("transit:unified-transport", words("قارن بين القطر والأتوبيس", "Compare rail and coach journeys"))
        if (Regex("ضاعت|فاقد|اتسرق|lost").containsMatchIn(q) && Regex("بطاق|national id").containsMatchIn(q))
            items.firstOrNull { it.target == "service:id-lost" && "services" !in disabled }?.let { hits.add(0, it) }
        for ((key, ar, en) in prayers) {
            val name = SearchIndex.norm(ar)
            if (q == name || q == en || ((q.endsWith(" $name") || q.endsWith(" $en")) &&
                Regex("ميعاد|موعد|اذان|صلاه|امتي|وقت|time").containsMatchIn(q))) {
                val time = times[key]?.takeIf { it.isNotBlank() }
                add("worship", words("صلاة $ar النهارده", "$key today"), time ?: words("راجع مواقيت منطقتك", "Check local times"))
            }
        }
        if (hits.isEmpty()) return base
        val direct = SearchGroup(words("وصول سريع", "Quick results"), hits)
        val others = base.groups.map { group -> group.copy(items = group.items.filterNot { row -> hits.any { it.target == row.target } }) }
            .filter { it.items.isNotEmpty() }
        return base.copy(groups = listOf(direct) + others, nearest = emptyList())
    }
}
