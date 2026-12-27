package eg.rafeeq.app.goals

import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.expenses.Json

/**
 * Life goals, ported from src/components/Goals.jsx (2.10.53).
 * Pure logic only: no storage, no Compose. The screen passes the raw stored string in and out.
 */
object GoalsStore {
    /** Legacy storage key, Goals.jsx:6. */
    const val KEY = "rafeeq_life_goals_v1"

    /** Per-row deletion tombstones, same pattern as expenses
     *  (ExpensesLog.EXPENSES_DELETED_KEY): a JSON array of {"id","deletedAt"}
     *  that syncs with the goals group (the rfq_goals prefix already routes
     *  it there), so a goal deleted here is not resurrected by another
     *  device's copy. Ids are unique per goal (re-adding mints a new id),
     *  so a tombstone wins for its id. */
    const val DELETED_KEY = "rfq_goals_deleted_v1"

    val CATEGORIES = listOf("شخصي", "الأسرة", "المستندات", "التعليم", "الشغل", "الصحة")

    data class Milestone(val count: Int, val title: String, val detail: String)

    /** Goals.jsx:9-14, in order. */
    val MILESTONES = listOf(
        Milestone(1, "أول خطوة", "أنجزت أول هدف ليك"),
        Milestone(3, "ماشي بثبات", "أنجزت 3 أهداف"),
        Milestone(5, "صاحب إنجاز", "أنجزت 5 أهداف"),
        Milestone(10, "خطوات كبيرة", "أنجزت 10 أهداف")
    )

    /** «year» · «month» · «open» — which list the goal belongs to. Old rows load as «open»: guessing a period for
     *  them would file them under a month nobody chose. */
    val PERIODS = listOf("month", "year", "open")

    data class Goal(
        val id: String,
        val title: String,
        val category: String,
        val due: String,
        val done: Boolean,
        val createdAt: Long,
        val completedAt: Long?,
        val period: String = "open",
        /** «2026» or «2026-12»; only a fallback anchor — see [effectivePeriodKey]. */
        val periodKey: String = "",
        val reminderEnabled: Boolean = false,
        /** "HH:MM", empty when no reminder. */
        val reminderTime: String = ""
    )

    data class Stats(
        val done: Int,
        val active: Int,
        val progress: Int,
        val earned: List<Milestone>
    )

    fun fromJson(row: Map<String, Any?>): Goal? {
        val id = Json.string(row["id"]) ?: return null
        return Goal(
            id = id,
            title = Json.string(row["title"]) ?: "",
            category = Json.string(row["category"]) ?: CATEGORIES.first(),
            due = Json.string(row["due"]) ?: "",
            done = Json.bool(row["done"]) ?: false,
            createdAt = Json.number(row["createdAt"])?.toLong() ?: 0L,
            completedAt = Json.number(row["completedAt"])?.toLong(),
            period = Json.string(row["period"])?.takeIf { it in PERIODS } ?: "open",
            periodKey = Json.string(row["periodKey"]) ?: "",
            reminderEnabled = Json.bool(row["reminderEnabled"]) ?: false,
            reminderTime = Json.string(row["reminderTime"]) ?: ""
        )
    }

    fun toJson(goal: Goal): Map<String, Any?> = linkedMapOf(
        "id" to goal.id,
        "title" to goal.title,
        "category" to goal.category,
        "due" to goal.due,
        "done" to goal.done,
        "createdAt" to goal.createdAt,
        "completedAt" to goal.completedAt,
        "period" to goal.period,
        "periodKey" to goal.periodKey,
        "reminderEnabled" to goal.reminderEnabled,
        "reminderTime" to goal.reminderTime
    )

    /**
     * The goals list as it really stands. The plain [read] answered "no goals" to a payload it could not parse, which
     * is the same mistake the inbox made: the screen then stated an empty list as a fact.
     */
    /** Deleted goal ids with their deletion millis. Unreadable sidecar = no tombstones known. */
    fun tombstones(text: String?): Map<String, Long> = try {
        val rows = Json.asArray(Json.parse(text ?: "[]")) ?: emptyList()
        rows.mapNotNull { Json.asObject(it) }
            .mapNotNull { row -> Json.string(row["id"])?.takeIf { it.isNotEmpty() }
                ?.let { it to (Json.number(row["deletedAt"])?.toLong() ?: 0L) } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, stamps) -> stamps.max() }
    } catch (e: Exception) { emptyMap() }

    /** The sidecar with [id] recorded deleted at [nowMs]; newest stamp per id, sorted by deletion time. */
    fun recordDeletion(text: String?, id: String, nowMs: Long): String {
        if (id.isEmpty()) return text ?: "[]"
        val next = tombstones(text).toMutableMap()
        next[id] = maxOf(next[id] ?: 0L, nowMs)
        return Json.write(
            next.entries.sortedBy { it.value }.map { linkedMapOf<String, Any?>("id" to it.key, "deletedAt" to it.value) }
        )
    }

    fun withoutDeleted(rows: List<Goal>, deletedText: String?): List<Goal> {
        val deleted = tombstones(deletedText)
        return if (deleted.isEmpty()) rows else rows.filter { it.id !in deleted }
    }

    fun readState(text: String?, deletedText: String? = null): eg.rafeeq.app.storage.Stored<List<Goal>> =
        eg.rafeeq.app.storage.StoredRead.parse(text) { raw ->
            val parsed = Json.asArray(Json.parseComplete(raw)) ?: return@parse null
            val rows = parsed.map { item -> Json.asObject(item)?.let { fromJson(it) } ?: return@parse null }
            if (rows.any { it.id.isBlank() }) return@parse null
            withoutDeleted(rows, deletedText)
        }

    fun read(text: String?, deletedText: String? = null): List<Goal> =
        eg.rafeeq.app.storage.StoredRead.valueOrEmpty(readState(text, deletedText))

    /** A retained screen may predate a sync. Never replace a different visible list. */
    fun matchesSnapshot(visible: List<Goal>, stored: List<Goal>): Boolean = visible == stored

    fun write(rows: List<Goal>, deletedText: String? = null): String =
        Json.write(withoutDeleted(rows, deletedText).map { toJson(it) })

    /** Deletes goal [id]: tombstone sidecar first, then the filtered list for the caller to persist. */
    fun delete(rows: List<Goal>, id: String, deletedText: String?, nowMs: Long): Pair<List<Goal>, String> {
        val sidecar = recordDeletion(deletedText, id, nowMs)
        return withoutDeleted(remove(rows, id), sidecar) to sidecar
    }

    /** Goals.jsx:30-35 — blank titles are ignored; a new goal goes to the top. */
    fun add(
        rows: List<Goal>, title: String?, category: String?, due: String?, nowMs: Long,
        period: String = "month", reminderEnabled: Boolean = false, reminderTime: String = "",
    ): List<Goal> {
        val trimmed = (title ?: "").trim()
        if (trimmed.isEmpty()) return rows
        val p = period.takeIf { it in PERIODS } ?: "month"
        val goal = Goal(
            id = "goal_$nowMs",
            title = trimmed.take(100),
            category = category ?: CATEGORIES.first(),
            due = due ?: "",
            done = false,
            createdAt = nowMs,
            completedAt = null,
            period = p,
            periodKey = anchorKey(p, due ?: "", nowMs),
            reminderEnabled = reminderEnabled && reminderTime.isNotBlank(),
            reminderTime = reminderTime
        )
        return listOf(goal) + rows
    }

    /** The anchor a goal is filed under when it has no due date: this month or this year. */
    fun anchorKey(period: String, dueIso: String, nowMs: Long): String {
        val day = dueDay(dueIso) ?: java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return when (period) {
            "year" -> "%04d".format(java.util.Locale.US, day.year)
            "month" -> "%04d-%02d".format(java.util.Locale.US, day.year, day.monthValue)
            else -> ""
        }
    }

    /**
     * The period a goal is counted in. A goal with a due date is filed under the due date's own month or year,
     * whatever its stored anchor says: moving the target from December to January moves the goal with it, so a
     * «أهداف ديسمبر» tab can never list something due in January. The stored key is only the fallback for a goal
     * with no date, which is why it cannot go stale.
     */
    fun effectivePeriodKey(goal: Goal): String {
        val due = dueDay(goal.due) ?: return goal.periodKey
        return when (goal.period) {
            "year" -> "%04d".format(java.util.Locale.US, due.year)
            "month" -> "%04d-%02d".format(java.util.Locale.US, due.year, due.monthValue)
            else -> goal.periodKey
        }
    }

    fun dueDay(iso: String): java.time.LocalDate? = try {
        if (iso.isBlank()) null else java.time.LocalDate.parse(iso)
    } catch (e: Exception) { null }

    /** Goals in the month (or year) of [nowMs]. */
    fun inPeriod(rows: List<Goal>, period: String, nowMs: Long): List<Goal> {
        val now = java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val want = when (period) {
            "year" -> "%04d".format(java.util.Locale.US, now.year)
            "month" -> "%04d-%02d".format(java.util.Locale.US, now.year, now.monthValue)
            else -> return rows
        }
        return rows.filter { it.period == period && effectivePeriodKey(it) == want }
    }

    /** Open goals with a date, overdue first and then nearest: «إيه الجاي». */
    fun upcoming(rows: List<Goal>, nowMs: Long): List<Goal> {
        val today = java.time.Instant.ofEpochMilli(nowMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return rows.filter { !it.done }
            .mapNotNull { g -> dueDay(g.due)?.let { it to g } }
            .sortedWith(compareBy({ if (it.first.isBefore(today)) 0 else 1 }, { it.first }))
            .map { it.second }
    }

    /** Goals.jsx:36 — flips done and stamps or clears completedAt. */
    fun toggle(rows: List<Goal>, id: String, nowMs: Long): List<Goal> = rows.map { goal ->
        if (goal.id != id) goal
        else goal.copy(done = !goal.done, completedAt = if (!goal.done) nowMs else null)
    }

    /** Goals.jsx:37 */
    fun remove(rows: List<Goal>, id: String): List<Goal> = rows.filter { it.id != id }

    /** Goals.jsx:24-27 */
    fun stats(rows: List<Goal>): Stats {
        val done = rows.count { it.done }
        val progress = if (rows.isEmpty()) 0 else Math.round(done.toDouble() / rows.size * 100).toInt()
        return Stats(
            done = done,
            active = rows.size - done,
            progress = progress,
            earned = MILESTONES.filter { done >= it.count }
        )
    }

    /** Goals.jsx:28 — filter is one of all / active / done; anything else shows everything. */
    fun visible(rows: List<Goal>, filter: String?): List<Goal> = when (filter) {
        "active" -> rows.filter { !it.done }
        "done" -> rows.filter { it.done }
        else -> rows
    }

    /** Goals.jsx:50 */
    // The Arabic sentence is built exactly as before and handed to ExpensesChrome.tr as its key: the dictionary
    // carries both the singular and the plural template, so Arabic output is unchanged and English reads English.
    // parity/goals/GoalsParityTest compares the Arabic text, so the wording here must not move.
    fun activeLine(active: Int): String = if (active > 0) {
        val key = if (active == 1) "فاضلك {active} هدف على قائمتك" else "فاضلك {active} أهداف على قائمتك"
        ExpensesChrome.tr(key, mapOf("active" to active))
    } else {
        ExpensesChrome.tr("كل أهدافك الحالية خلصت — برافو عليك")
    }
}
