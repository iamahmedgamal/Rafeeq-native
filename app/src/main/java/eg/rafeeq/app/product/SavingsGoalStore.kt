package eg.rafeeq.app.product

import eg.rafeeq.app.storage.KeyValueStore

/**
 * One savings goal, kept on this device only (not part of the account sync: no new synced document, no schema
 * change). Stored as three plain numbers; anything unreadable reads as "no goal" rather than as a goal of zero.
 */
object SavingsGoalStore {
    const val KEY = "rfq_savings_goal_v1"

    data class Goal(val target: Double, val saved: Double, val monthly: Double)

    fun parse(raw: String?): Goal? {
        val parts = raw?.split(";") ?: return null
        if (parts.size != 3) return null
        val n = parts.map { it.trim().toDoubleOrNull()?.takeIf { v -> v.isFinite() && v >= 0.0 } ?: return null }
        return if (n[0] > 0.0) Goal(n[0], n[1], n[2]) else null
    }

    fun encode(goal: Goal): String = "${goal.target};${goal.saved};${goal.monthly}"

    fun read(store: KeyValueStore): Goal? = parse(store.get(KEY))
    fun write(store: KeyValueStore, goal: Goal) = store.set(KEY, encode(goal))
    fun clear(store: KeyValueStore) = store.set(KEY, "")
}
