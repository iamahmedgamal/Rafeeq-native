package eg.rafeeq.app.goals

import eg.rafeeq.app.core.DailyNotifier
import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.worship.KhatmaReminder
import org.json.JSONObject

/**
 * A goal's daily reminder, on the alarm path the app already keeps alive.
 *
 * This is not a second reminder system: it schedules through [DailyNotifier], the same one the khatma reminder and
 * the service reminders use, so the notification survives a reboot (BootReceiver → rearmAll) and a force-stop
 * (ReplanWorker every six hours). What it owns is the id space — 30000..38191, its own band — and the rule about
 * which goals are armed.
 *
 * Two rules decide that: a reminder never fires for a goal that is done (a reminder for finished work teaches people
 * to turn reminders off), and a goal with no usable time is not armed at all rather than armed at midnight.
 */
object GoalReminders {
    const val BASE = 30000
    const val SPAN = 0x2000
    private const val KEY = "rfq_goal_reminder_ids"

    fun title(goalTitle: String): String = ExpensesChrome.tr("هدف النهاردة: {title}", mapOf("title" to goalTitle))
    /**
     * It used to say «خطوة واحدة النهاردة وخلاص» - a promise that one step closes the goal, which the app does
     * not do (28 Dec). A reminder that overpromises is a reminder people learn to ignore.
     */
    val BODY: String get() = ExpensesChrome.tr("لسه مفتوح. خد خطوة النهاردة.")

    /** Goals that should be armed right now. */
    fun armed(goals: List<GoalsStore.Goal>): List<GoalsStore.Goal> = goals.filter {
        it.reminderEnabled && !it.done && KhatmaReminder.parse(it.reminderTime) != null
    }

    private fun read(store: KeyValueStore): MutableMap<String, Int> {
        val raw = runCatching { JSONObject(store.get(KEY) ?: "{}") }.getOrNull() ?: JSONObject()
        val out = linkedMapOf<String, Int>()
        for (key in raw.keys()) {
            val id = raw.optInt(key, -1)
            if (id in BASE until BASE + SPAN) out[key] = id
        }
        return out
    }

    private fun write(store: KeyValueStore, ids: Map<String, Int>) {
        val json = JSONObject()
        for ((goalId, id) in ids) json.put(goalId, id)
        store.set(KEY, json.toString())
    }

    /** The next free slot, probing forward so two goals can never share one alarm. */
    private fun allocate(taken: Collection<Int>): Int {
        val used = taken.toSet()
        var slot = BASE
        while (slot in used && slot < BASE + SPAN) slot++
        return slot
    }

    /**
     * Brings the alarms in line with [goals]: arms what should be armed, cancels what should not. Safe to call on
     * every save and from the replan worker — the registry is the record, so a repeat call changes nothing.
     */
    fun sync(store: KeyValueStore, goals: List<GoalsStore.Goal>, notifier: DailyNotifier) {
        val registry = read(store)
        val wanted = armed(goals).associateBy { it.id }
        for ((goalId, id) in registry.toMap()) {
            if (goalId !in wanted) {
                runCatching { notifier.cancel(id) }
                registry.remove(goalId)
            }
        }
        for ((goalId, goal) in wanted) {
            val at = KhatmaReminder.parse(goal.reminderTime) ?: continue
            val id = registry[goalId] ?: allocate(registry.values).also { registry[goalId] = it }
            runCatching { notifier.scheduleDaily(id, at.hour, at.minute, title(goal.title), BODY) }
        }
        write(store, registry)
    }
}
