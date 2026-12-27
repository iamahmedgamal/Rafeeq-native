package eg.rafeeq.app.expenses

import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import kotlin.math.floor
import kotlin.random.Random
import eg.rafeeq.app.i18n.ExpensesChrome

/** The minimal key-value surface the store needs; the foundation's KeyValueStore adapts to it. */
interface ExpensesKeyValue {
    fun get(key: String): String?
    fun set(key: String, value: String)
    fun remove(key: String)
}

/**
 * Port of src/utils/expensesStore.js: the manual expense log («مصروفاتك»). Local only.
 * Every rule is the legacy rule: amounts are cent-rounded, a period starts on the chosen
 * day (1..28), an edited entry with a bad date keeps its own date, and the old bills log
 * is merged once behind an id prefix that cannot collide.
 */
object ExpensesLog {
    const val EXPENSES_KEY = "rfq_expenses_v1"
    const val EXPENSES_SETTINGS_KEY = "rfq_expenses_settings_v1"
    /** Per-row deletion tombstones: a JSON array of {"id","deletedAt"} that syncs with the
     *  expenses group, so a row deleted here is not resurrected by another device's copy.
     *  Ids are unique per row (re-adding mints a new id), so a tombstone wins for its id. */
    const val EXPENSES_DELETED_KEY = "rfq_expenses_deleted_v1"
    const val EXPENSES_TZ = "Africa/Cairo"
    const val MAX_AMOUNT = 10_000_000.0
    const val LEGACY_EXPENSES_KEY = "rfq_smart_expenses"
    const val LEGACY_MIGRATED_KEY = "rfq_expenses_merged_v1"
    const val EXPENSES_CHANGED_EVENT = "rfq-expenses-changed"

    data class Category(val id: String, val label: String, val icon: String)

    val EXPENSE_CATS = listOf(
        Category("food", "أكل وشرب", "Utensils"),
        Category("transport", "مواصلات", "Bus"),
        Category("shopping", "تسوق", "ShoppingBag"),
        Category("home", "البيت", "Home"),
        Category("health", "صحة", "Pill"),
        Category("kids", "الأولاد", "Baby"),
        Category("fun", "خروج وترفيه", "PartyPopper"),
        Category("other", "أخرى", "Package")
    )
    private val CAT_IDS = EXPENSE_CATS.map { it.id }.toSet()
    private val LEGACY_CATS = mapOf(
        "food" to "food", "transit" to "transport", "health" to "health",
        "bills" to "home", "schools" to "kids", "other" to "other"
    )

    fun catOf(id: String?): Category = EXPENSE_CATS.firstOrNull { it.id == id } ?: EXPENSE_CATS.last()

    /** A user-made category id (`custom_<n>`, or a legacy `custom_<uuid>`). It must survive
     *  make/update/summarize as itself: folding it into "other" silently re-filed every
     *  expense the person had put in their own category. */
    private val CUSTOM_CAT_RE = Regex("^custom_[A-Za-z0-9][A-Za-z0-9_-]{0,63}$")
    fun isCustomCategory(id: String?): Boolean = id != null && CUSTOM_CAT_RE.matches(id)
    private fun storedCategory(category: String?): String =
        if (category != null && (category in CAT_IDS || isCustomCategory(category))) category else "other"

    /** Legacy billCalc category id → stored category id. Same table the migration uses. */
    fun storeCategoryFor(legacyId: String?): String {
        val id = legacyId ?: return "other"
        return LEGACY_CATS[id] ?: if (id in CAT_IDS) id else "other"
    }

    data class Expense(
        val id: String,
        val amount: Double,
        val category: String,
        val note: String,
        val date: String,
        val createdAt: Long,
        val kind: String? = null,
        val categoryLabel: String? = null
    ) {
        fun toJson(): Map<String, Any?> {
            val map = linkedMapOf<String, Any?>(
                "id" to id, "amount" to amount, "category" to category,
                "note" to note, "date" to date, "createdAt" to createdAt
            )
            if (kind != null) map["kind"] = kind
            if (categoryLabel != null) map["categoryLabel"] = categoryLabel
            return map
        }
    }

    fun fromJson(row: Map<String, Any?>): Expense? {
        val id = Json.string(row["id"]) ?: return null
        val amount = Json.number(row["amount"]) ?: return null
        return Expense(
            id = id,
            amount = amount,
            category = Json.string(row["category"]) ?: "other",
            note = Json.string(row["note"]) ?: "",
            date = Json.string(row["date"]) ?: "",
            createdAt = Json.number(row["createdAt"])?.toLong() ?: 0L,
            kind = Json.string(row["kind"]),
            categoryLabel = Json.string(row["categoryLabel"])
        )
    }

    fun cents(value: Double): Double = Math.round(value * 100) / 100.0

    /** Today's date in Cairo as yyyy-mm-dd. */
    fun cairoDateKey(now: Instant): String = LocalDate.ofInstant(now, BudgetTotals.CAIRO).toString()

    fun isDateKey(key: String?): Boolean {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(key ?: "") ?: return false
        val y = m.groupValues[1].toInt()
        val mo = m.groupValues[2].toInt()
        val d = m.groupValues[3].toInt()
        return try {
                val date = LocalDate.of(y, mo, d)
                date.year == y && date.monthValue == mo && date.dayOfMonth == d
        } catch (e: Exception) {
            false
        }
    }

    /** Month start day is limited to 1..28 so it exists in every month. */
    fun clampStartDay(value: Any?): Int {
        val n = when (value) {
            is Number -> floor(value.toDouble())
            is String -> value.toDoubleOrNull()?.let { floor(it) } ?: Double.NaN
            else -> Double.NaN
        }
        if (n.isNaN() || n.isInfinite()) return 1
        return minOf(28.0, maxOf(1.0, n)).toInt()
    }

    data class Period(val start: String, val end: String, val startDay: Int)

    /** The period [start, end) that contains [todayKey]. */
    fun periodFor(todayKey: String?, startDay: Int = 1): Period? {
        if (!isDateKey(todayKey)) return null
        val sd = clampStartDay(startDay)
        var y = todayKey!!.substring(0, 4).toInt()
        var m = todayKey.substring(5, 7).toInt()
        val d = todayKey.substring(8, 10).toInt()
        if (d < sd) {
            m -= 1
            if (m == 0) { m = 12; y -= 1 }
        }
        var ey = y
        var em = m + 1
        if (em == 13) { em = 1; ey += 1 }
        val p = { n: Int -> n.toString().padStart(2, '0') }
        return Period("$y-${p(m)}-${p(sd)}", "$ey-${p(em)}-${p(sd)}", sd)
    }

    fun inPeriod(dateKey: String?, period: Period?): Boolean =
        period != null && isDateKey(dateKey) && dateKey!! >= period.start && dateKey < period.end

    sealed class Result {
        data class Ok<T>(val value: T) : Result()
        data class Fail(val error: String) : Result()
    }

    data class MakeResult(val ok: Boolean, val entry: Expense? = null, val error: String? = null)

    fun makeExpense(
        amount: Any?,
        category: String?,
        note: String?,
        date: String?,
        now: Instant,
        idFactory: (Long) -> String = { millis -> "ex_" + millis.toString(36) + Random.nextInt(1296, 1679616).toString(36).padStart(4, '0').take(4) },
        categoryLabel: String? = null
    ): MakeResult {
        val value = BudgetTotals.parseAmount(if (amount is String) amount else (amount as? Number)?.toDouble() ?: Double.NaN)
        // 0.004 is > 0 but cent-rounds to 0.00, and clean() drops 0 rows on the next
        // load: the expense would be accepted, shown, then vanish. Refuse it up front.
        if (value.isNaN() || value <= 0 || cents(value) <= 0) return MakeResult(false, error = "amount")
        if (value > MAX_AMOUNT) return MakeResult(false, error = "amount_too_large")
        val day = if (!date.isNullOrEmpty() && isDateKey(date)) date else cairoDateKey(now)
        if (day.isEmpty()) return MakeResult(false, error = "date")
        return MakeResult(
            true,
            Expense(
                id = idFactory(now.toEpochMilli()),
                amount = cents(value),
                category = storedCategory(category),
                note = (note ?: "").trim().take(80),
                date = day,
                createdAt = now.toEpochMilli(),
                categoryLabel = if (isCustomCategory(category)) categoryLabel?.trim()?.take(40)?.ifEmpty { null } else null
            )
        )
    }

    fun clean(rows: List<Expense>?): List<Expense> =
        (rows ?: emptyList()).filter { it.id.isNotEmpty() && it.amount.isFinite() && it.amount > 0 && isDateKey(it.date) }

    data class UpdateResult(val ok: Boolean, val rows: List<Expense>? = null, val error: String? = null)

    /** An invalid date keeps the entry's own date (never jumps to today). */
    fun updateExpense(
        rows: List<Expense>?,
        id: String,
        amount: Any?,
        category: String?,
        note: String?,
        date: String?,
        categoryLabel: String? = null
    ): UpdateResult {
        val list = clean(rows)
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return UpdateResult(false, error = "missing")
        val value = BudgetTotals.parseAmount(if (amount is String) amount else (amount as? Number)?.toDouble() ?: Double.NaN)
        if (value.isNaN() || value <= 0 || cents(value) <= 0) return UpdateResult(false, error = "amount")
        if (value > MAX_AMOUNT) return UpdateResult(false, error = "amount_too_large")
        val day = if (!date.isNullOrEmpty() && isDateKey(date)) date else list[index].date
        val next = list.toMutableList()
        val newCategory = storedCategory(category)
        next[index] = list[index].copy(
            amount = cents(value),
            category = newCategory,
            note = (note ?: "").trim().take(80),
            date = day,
            // A label from the old category must not ride along onto a different one.
            categoryLabel = when {
                !isCustomCategory(newCategory) -> null
                categoryLabel != null -> categoryLabel.trim().take(40).ifEmpty { null }
                newCategory == list[index].category -> list[index].categoryLabel
                else -> null
            }
        )
        return UpdateResult(true, next.toList())
    }

    /** Current financial rows cannot be silently dropped during a rewrite. */
    private fun currentRows(text: String): List<Expense>? {
        val array = Json.asArray(Json.parseComplete(text)) ?: return null
        val rows = array.map { item -> Json.asObject(item)?.let(::fromJson) ?: return null }
        return rows.takeIf { clean(it).size == it.size }
    }

    /** One-time merge of the old Bills-screen log (rfq_smart_expenses). The old key is left untouched. */
    fun migrateLegacyExpenses(store: ExpensesKeyValue?, now: Instant): Int {
        if (store == null) return 0
        return try {
                if (!store.get(LEGACY_MIGRATED_KEY).isNullOrEmpty()) return 0
                val legacyRaw = store.get(LEGACY_EXPENSES_KEY)
                val legacy = if (legacyRaw.isNullOrBlank()) emptyList()
                    else Json.asArray(Json.parseComplete(legacyRaw)) ?: return 0
                // A current log that will not parse is not an empty log: overwriting it with
                // only the legacy rows would destroy whatever recovery was still possible,
                // and the migrated flag would seal it. Leave both keys untouched.
                val currentRaw = store.get(EXPENSES_KEY)
                val current = if (currentRaw.isNullOrBlank()) emptyList()
                    else currentRows(currentRaw) ?: return 0
                val seen = current.map { it.id }.toMutableSet()
                val added = ArrayList<Expense>()
                for (raw in legacy) {
                    val old = Json.asObject(raw) ?: continue
                    val amount = BudgetTotals.parseAmount(old["amount"])
                    if (amount.isNaN() || amount <= 0 || cents(amount) <= 0 || amount > MAX_AMOUNT) continue
                    val oldId = Json.string(old["id"]) ?: ""
                    val stamp = Regex("^exp_(\\d{10,})").find(oldId)?.groupValues?.get(1)?.toLongOrNull()
                        ?: Json.number(old["createdAt"])?.toLong() ?: 0L
                    val oldDate = Json.string(old["date"])
                    // A corrupt stamp outside Instant's range must skip this row, not abort the whole merge.
                    val date = if (isDateKey(oldDate)) oldDate!!
                        else if (stamp > 0) runCatching { cairoDateKey(Instant.ofEpochMilli(stamp)) }.getOrDefault("") else ""
                    if (date.isEmpty()) continue
                    val id = "lg_" + (oldId.ifEmpty { if (stamp > 0) stamp.toString() else added.size.toString() })
                    if (id in seen) continue
                    seen.add(id)
                    added.add(
                        Expense(
                            id = id,
                            amount = cents(amount),
                            category = LEGACY_CATS[Json.string(old["category"])] ?: "other",
                            note = (Json.string(old["note"]) ?: "").trim().take(80),
                            date = date,
                            createdAt = if (stamp > 0) stamp else now.toEpochMilli(),
                            kind = if (Json.string(old["kind"]) == "income") "income" else null,
                            categoryLabel = Json.string(old["categoryLabel"])?.take(40)
                        )
                    )
                }
                store.set(EXPENSES_KEY, Json.write((current + added).map { it.toJson() }))
                store.set(LEGACY_MIGRATED_KEY, "1")
                added.size
        } catch (e: Exception) {
            0
        }
    }

    // A partly readable sidecar is not permission to rewrite just the surviving ids.
    private fun readDeletions(store: ExpensesKeyValue?): Map<String, Long>? {
        return try {
            val raw = store?.get(EXPENSES_DELETED_KEY) ?: return emptyMap()
            val rows = Json.asArray(Json.parseComplete(raw)) ?: return null
            val result = mutableMapOf<String, Long>()
            for (item in rows) {
                val row = Json.asObject(item) ?: return null
                val id = Json.string(row["id"])?.takeIf { it.isNotEmpty() } ?: return null
                val stamp = Json.number(row["deletedAt"]) ?: return null
                if (!stamp.isFinite() || stamp < 0 || stamp >= Long.MAX_VALUE.toDouble() || stamp != floor(stamp)) return null
                result[id] = maxOf(result[id] ?: 0L, stamp.toLong())
            }
            result
        } catch (_: Exception) { null }
    }

    fun tombstones(store: ExpensesKeyValue?): Map<String, Long> = readDeletions(store).orEmpty()

    @Synchronized
    fun recordDeletion(store: ExpensesKeyValue?, id: String, nowMillis: Long): Boolean {
        if (store == null || id.isEmpty() || nowMillis < 0) return false
        val next = readDeletions(store)?.toMutableMap() ?: return false
        next[id] = maxOf(next[id] ?: 0L, nowMillis)
        return try {
            val encoded = Json.write(
                next.entries.sortedBy { it.value }.map { linkedMapOf<String, Any?>("id" to it.key, "deletedAt" to it.value) }
            )
            store.set(EXPENSES_DELETED_KEY, encoded)
            store.get(EXPENSES_DELETED_KEY) == encoded
        } catch (_: Exception) { false }
    }

    /** Deletes row [id]: tombstone first, then the filtered list for the caller to persist. */
    fun deleteExpense(rows: List<Expense>?, id: String, store: ExpensesKeyValue?, nowMillis: Long): List<Expense> {
        if (!recordDeletion(store, id, nowMillis)) return clean(rows)
        return clean(rows).filter { it.id != id }
    }

    /** The log as it really stands: absent, readable, or unreadable. A corrupt log is not an empty one. */
    fun loadExpensesState(store: ExpensesKeyValue?, now: Instant): eg.rafeeq.app.storage.Stored<List<Expense>> {
        val deleted = readDeletions(store) ?: return eg.rafeeq.app.storage.Stored.Broken("expense deletions")
        migrateLegacyExpenses(store, now)
        val raw = try { store?.get(EXPENSES_KEY) } catch (e: Exception) {
            return eg.rafeeq.app.storage.Stored.Broken(e.javaClass.simpleName)
        }
        return eg.rafeeq.app.storage.StoredRead.parse(raw) { text ->
            val rows = currentRows(text) ?: return@parse null
            rows.filter { it.id !in deleted }
        }
    }

    fun loadExpenses(store: ExpensesKeyValue?, now: Instant): List<Expense> =
        eg.rafeeq.app.storage.StoredRead.valueOrEmpty(loadExpensesState(store, now))

    enum class SaveResult { SAVED, CHANGED, FAILED }

    fun saveExpenses(rows: List<Expense>?, store: ExpensesKeyValue?): Boolean =
        saveIfCurrent(rows, store, null) == SaveResult.SAVED

    // The screen can survive a widget add or sync. Validate the visible snapshot on the
    // same read used for integrity checking. This is not a transaction with external writers.
    @Synchronized
    fun saveIfCurrent(rows: List<Expense>?, store: ExpensesKeyValue?, expected: List<Expense>?): SaveResult {
        return try {
            if (store == null) return SaveResult.FAILED
            val current = store.get(EXPENSES_KEY)
            val existing = if (current.isNullOrBlank()) emptyList() else currentRows(current) ?: return SaveResult.FAILED
            val deleted = readDeletions(store) ?: return SaveResult.FAILED
            if (expected != null && existing.filter { it.id !in deleted } != expected) return SaveResult.CHANGED
            val encoded = Json.write(clean(rows).filter { it.id !in deleted }.map { it.toJson() })
            store.set(EXPENSES_KEY, encoded)
            if (store.get(EXPENSES_KEY) == encoded) SaveResult.SAVED else SaveResult.FAILED
        } catch (e: Exception) {
            SaveResult.FAILED
        }
    }

    fun loadStartDay(store: ExpensesKeyValue?): Int = try {
        val parsed = Json.asObject(Json.parse(store?.get(EXPENSES_SETTINGS_KEY) ?: "{}"))
        clampStartDay(parsed?.get("startDay") ?: 1)
    } catch (e: Exception) {
        1
    }

    fun saveStartDay(day: Any?, store: ExpensesKeyValue?): Boolean {
        return try {
            if (store == null) return false
            store.set(EXPENSES_SETTINGS_KEY, Json.write(mapOf("startDay" to clampStartDay(day))))
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Newest first: by date, then by time added. */
    fun sortExpenses(rows: List<Expense>): List<Expense> = rows.sortedWith(
        compareByDescending<Expense> { it.date }.thenByDescending { it.createdAt }
    )

    data class CategoryTotal(val id: String, val total: Double)
    data class Summary(
        val spent: Double,
        val today: Double,
        val count: Int,
        val cats: List<CategoryTotal>,
        val rows: List<Expense>
    )

    fun summarize(rows: List<Expense>?, period: Period?, todayKey: String): Summary {
        val list = clean(rows).filter { it.kind != "income" && inPeriod(it.date, period) }
        val byCat = LinkedHashMap<String, Double>()
        var spent = 0.0
        var today = 0.0
        for (r in list) {
            spent = cents(spent + r.amount)
            if (r.date == todayKey) today = cents(today + r.amount)
            val id = storedCategory(r.category)
            byCat[id] = cents((byCat[id] ?: 0.0) + r.amount)
        }
        val cats = byCat.entries.map { CategoryTotal(it.key, it.value) }.sortedByDescending { it.total }
        return Summary(spent, today, list.size, cats, sortExpenses(list))
    }

    data class DayTotal(val date: String, val total: Double)

    /** Real recorded spending for the last [days] days ending [todayKey], oldest first. */
    fun dailyTotals(rows: List<Expense>?, todayKey: String, days: Int = 7): List<DayTotal> {
        if (!isDateKey(todayKey) || days <= 0) return emptyList()
        val end = LocalDate.parse(todayKey)
        val byDay = clean(rows).filter { it.kind != "income" }.groupBy { it.date }
            .mapValues { (_, list) -> cents(list.sumOf { it.amount }) }
        return (days - 1 downTo 0).map { offset ->
            val date = end.minusDays(offset.toLong()).toString()
            DayTotal(date, byDay[date] ?: 0.0)
        }
    }

    /** JS String(number): a whole number keeps no decimal part. */
    fun jsNum(value: Double): String {
        if (value.isNaN()) return "NaN"
        if (value == Math.floor(value) && Math.abs(value) < 1e15) return value.toLong().toString()
        return value.toString()
    }

    /** One format everywhere: 1,400.50 and 120.00 (always two decimals, Latin digits). */
    fun fmtMoney(value: Double?): String =
        String.format(Locale.US, "%,.2f", value ?: 0.0)

    /**
     * The same money without the cents when there are none (Claude, 27 Dec 2026): «0.00 ج.م» on the widget
     * read as a calculator, not a card. 0 is «0», 1234.5 is «1,234.50», 1234 is «1,234». The decimals appear
     * exactly when the amount has piastres, so nothing is rounded away.
     */
    /**
     * The same rule applied to an already formatted line: «0.00 ج.م» -> «0 ج.م». The widget draws this at the
     * display edge, so `expensesWidgetData` keeps returning exactly what the legacy port returns and the parity
     * tests stay the contract (main, 27 Dec 2026).
     */
    fun fmtMoneyShortText(text: String?): String? =
        text?.replace(Regex("(\\d[\\d,]*)\\.00(\\s*ج\\.م)"), "$1$2")

    fun fmtMoneyShort(value: Double?): String {
        val v = value ?: 0.0
        return if (v == kotlin.math.floor(v)) String.format(Locale.US, "%,.0f", v)
        else String.format(Locale.US, "%,.2f", v)
    }

    private val MONTHS = eg.rafeeq.app.i18n.GregorianMonths.ARABIC

    /** "5 نوفمبر" for a yyyy-mm-dd key. */
    /** "ديسمبر 2026" for a yyyy-mm key. The legacy month control is a native month input, which shows a month name
     *  in the reader's locale; a bare 12-2026 is an ISO fragment no reader parses as a month. */
    fun fmtMonth(key: String?): String {
        val k = key ?: ""
        if (k.length < 7) return k
        val m = k.substring(5, 7).toIntOrNull() ?: return k
        if (m !in 1..12) return k
        return ExpensesChrome.tr(MONTHS[m - 1]) + " " + k.substring(0, 4)
    }

    fun fmtDay(key: String?): String {
        if (!isDateKey(key)) return ""
        val day = key!!.substring(8, 10).toInt()
        val month = ExpensesChrome.tr(MONTHS[key.substring(5, 7).toInt() - 1])
        return "$day $month"
    }

    /** Strings the Android expenses widget shows. */
    fun expensesWidgetData(store: ExpensesKeyValue?, now: Instant): Map<String, String> {
        val startDay = loadStartDay(store)
        val todayKey = cairoDateKey(now)
        val period = periodFor(todayKey, startDay) ?: return emptyMap()
        // A corrupted store is not a genuinely empty period. The widget must not announce zero spending.
        val stored = loadExpensesState(store, now)
        if (stored is eg.rafeeq.app.storage.Stored.Broken) {
            return mapOf("expMain" to ExpensesChrome.tr("تعذر قراءة المصروفات"))
        }
        val s = summarize(eg.rafeeq.app.storage.StoredRead.valueOrEmpty(stored), period, todayKey)
        return linkedMapOf(
            "expTitle" to ExpensesChrome.tr("💸 مصروفاتك"),
            "expMain" to ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to fmtMoney(s.spent))),
            "expSub" to if (s.count > 0) ExpensesChrome.tr("من {start} · {count} عملية", mapOf("start" to fmtDay(period.start), "count" to s.count))
            else ExpensesChrome.tr("من {start} · لسه مفيش مصروفات", mapOf("start" to fmtDay(period.start))),
            "expToday" to ExpensesChrome.tr("النهارده {amount} ج.م", mapOf("amount" to fmtMoney(s.today))),
            "expPeriodEnd" to period.end,
            "expPeriodStart" to period.start,
            "expSpentNum" to jsNum(s.spent),
            "expTodayNum" to jsNum(s.today),
            "expStartDay" to period.startDay.toString()
        )
    }
}
