package eg.rafeeq.app.notif

import eg.rafeeq.app.storage.KeyValueStore

/**
 * Whether the last rebuild of the prayer alarm window worked (main, 24 Dec).
 *
 * Both launch paths - the activity's resume and the home screen after it fetched the month - wrapped
 * `NotifReplan.fromStore` in `catch (e: Exception) { }`. A throw there left the phone with no alarms and nothing
 * anywhere saying so, and the prayer alarm is the one thing in this app a person relies on without opening it.
 *
 * The failure is written here, the next successful pass clears it, and «صلاتك» reads it: a marker the person can
 * see beats a log nobody reads, and the log is written too.
 */
object NotifReplanStatus {

    const val FAILED_AT = "notif_replan_failed_at"
    const val FAILED_REASON = "notif_replan_failed_reason"

    fun recordFailure(store: KeyValueStore, reason: String, nowMillis: Long = System.currentTimeMillis()) {
        store.set(FAILED_AT, nowMillis.toString())
        store.set(FAILED_REASON, reason.take(180))
    }

    fun clear(store: KeyValueStore) {
        store.set(FAILED_AT, "")
        store.set(FAILED_REASON, "")
    }

    /** The reason the last pass failed, or null when the last pass worked or none has run. */
    fun failedReason(store: KeyValueStore): String? = store.get(FAILED_REASON)?.takeIf { it.isNotBlank() }
}
