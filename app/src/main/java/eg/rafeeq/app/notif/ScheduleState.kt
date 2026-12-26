package eg.rafeeq.app.notif

import eg.rafeeq.app.storage.KeyValueStore

/**
 * What the last re-plan could actually do, kept so the notification settings can say it out loud.
 *
 * A plan that produces nothing in the future used to look exactly like a plan that worked: plan() filtered every past
 * instant out, the scheduler cancelled the old alarms, set none, and nothing anywhere said so. That is the quiet half
 * of the seven-day silence - a reboot after a week rebuilt nothing from a cache whose days had all passed.
 */
object ScheduleState {
    const val KEY = "rfq_notif_schedule_state"

    enum class S {
        SCHEDULED,
        NO_DAYS,
        NO_FUTURE,

        /**
         * Nothing was planned because the person turned all five prayers off (main, 25 Dec). An empty plan used to be
         * recorded as NO_FUTURE, and the settings screen reads that as «التنبيهات مش متظبطة» - a failure - when it is
         * the one case where nothing is wrong: the alarms are off because they were switched off.
         */
        DISABLED_BY_USER,
    }

    fun of(cachedDays: Int, planned: Int, allPrayersOff: Boolean = false): S = when {
        allPrayersOff -> S.DISABLED_BY_USER
        cachedDays <= 0 -> S.NO_DAYS
        planned <= 0 -> S.NO_FUTURE
        else -> S.SCHEDULED
    }

    fun save(store: KeyValueStore, state: S) { store.set(KEY, state.name) }

    fun read(store: KeyValueStore): S? = store.get(KEY)?.let { raw -> S.entries.firstOrNull { it.name == raw } }
}
