package eg.rafeeq.app.product

import eg.rafeeq.app.storage.KeyValueStore

/**
 * One savings goal: a target amount, what is saved so far, a monthly amount and when it was created.
 *
 * It travels with the account (main, 28 Dec 2026): the key belongs to the synced `settings` group in
 * [eg.rafeeq.app.sync.SyncPayloads], so the goal a person set on one phone is on the next one, and the local copy is
 * the cache that keeps it working offline. The shape is additive - a three-field value still parses, with
 * [Goal.createdAt] zero - so anything an older build wrote opens exactly as it was.
 *
 * Anything unreadable reads as "no goal" rather than as a goal of zero: a target of 0 is not a goal, and a screen
 * showing 0% of 0 is worse than a screen asking for the amount.
 */
object SavingsGoalStore {
    const val KEY = "rfq_savings_goal_v1"

    data class Goal(val target: Double, val saved: Double, val monthly: Double, val createdAt: Long = 0L)

    fun parse(raw: String?): Goal? {
        val parts = raw?.split(";") ?: return null
        if (parts.size != 3 && parts.size != 4) return null
        val n = parts.take(3).map { it.trim().toDoubleOrNull()?.takeIf { v -> v.isFinite() && v >= 0.0 } ?: return null }
        if (n[0] <= 0.0) return null
        val created = if (parts.size == 4) parts[3].trim().toLongOrNull()?.takeIf { it >= 0L } ?: return null else 0L
        return Goal(n[0], n[1], n[2], created)
    }

    fun encode(goal: Goal): String = "${goal.target};${goal.saved};${goal.monthly};${goal.createdAt}"

    fun read(store: KeyValueStore): Goal? = parse(store.get(KEY))
    fun write(store: KeyValueStore, goal: Goal) = store.set(KEY, encode(goal))
    fun clear(store: KeyValueStore) = store.set(KEY, "")
}
