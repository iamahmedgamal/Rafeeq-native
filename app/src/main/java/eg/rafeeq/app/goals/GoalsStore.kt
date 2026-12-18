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

    data class Goal(
        val id: String,
        val title: String,
        val category: String,
        val due: String,
        val done: Boolean,
        val createdAt: Long,
        val completedAt: Long?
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
            completedAt = Json.number(row["completedAt"])?.toLong()
        )
    }

    fun toJson(goal: Goal): Map<String, Any?> = linkedMapOf(
        "id" to goal.id,
        "title" to goal.title,
        "category" to goal.category,
        "due" to goal.due,
        "done" to goal.done,
        "createdAt" to goal.createdAt,
        "completedAt" to goal.completedAt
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
            val parsed = Json.asArray(Json.parse(raw)) ?: return@parse null
            withoutDeleted(parsed.mapNotNull { item -> Json.asObject(item)?.let { fromJson(it) } }, deletedText)
        }

    fun read(text: String?, deletedText: String? = null): List<Goal> =
        eg.rafeeq.app.storage.StoredRead.valueOrEmpty(readState(text, deletedText))

    fun write(rows: List<Goal>, deletedText: String? = null): String =
        Json.write(withoutDeleted(rows, deletedText).map { toJson(it) })

    /** Deletes goal [id]: tombstone sidecar first, then the filtered list for the caller to persist. */
    fun delete(rows: List<Goal>, id: String, deletedText: String?, nowMs: Long): Pair<List<Goal>, String> {
        val sidecar = recordDeletion(deletedText, id, nowMs)
        return withoutDeleted(remove(rows, id), sidecar) to sidecar
    }

    /** Goals.jsx:30-35 — blank titles are ignored; a new goal goes to the top. */
    fun add(rows: List<Goal>, title: String?, category: String?, due: String?, nowMs: Long): List<Goal> {
        val trimmed = (title ?: "").trim()
        if (trimmed.isEmpty()) return rows
        val goal = Goal(
            id = "goal_$nowMs",
            title = trimmed.take(100),
            category = category ?: CATEGORIES.first(),
            due = due ?: "",
            done = false,
            createdAt = nowMs,
            completedAt = null
        )
        return listOf(goal) + rows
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
