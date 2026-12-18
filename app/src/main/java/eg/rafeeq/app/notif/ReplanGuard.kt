package eg.rafeeq.app.notif

/**
 * The decision half of [NotifReplan]: whether a re-plan actually has to touch the alarms.
 *
 * Four things can ask for a rebuild within a second of each other - boot, launch, a refresh, a settings change - and
 * each rebuild cancels and rewrites the whole window. A run that would set exactly the plan the last run already set
 * changes nothing on the device, so it is skipped unless the last one is old enough to be worth repeating.
 *
 * Android-free on purpose: this is a pure decision, and it is tested as one.
 */
object ReplanGuard {
    /** A repeat of the same plan inside this window is not worth another cancel-and-set pass. */
    const val MIN_GAP_MILLIS = 60_000L

    /**
     * A [lastRunMillis] of zero means nothing has run in this process yet, so the first call always runs. [force] is
     * for the callers that know the window has to be rebuilt even though it would look identical: a clock or
     * timezone change, and the user editing a notification setting.
     */
    fun shouldRun(nowMillis: Long, lastRunMillis: Long, planKey: String, lastKey: String, force: Boolean = false): Boolean {
        if (force) return true
        if (lastRunMillis <= 0L) return true
        if (planKey != lastKey) return true
        // The clock moved backwards: the recorded run is from a moment that no longer exists, so recompute.
        if (nowMillis < lastRunMillis) return true
        return nowMillis - lastRunMillis >= MIN_GAP_MILLIS
    }

    /**
     * What would be scheduled, as one string: the ids and the exact instants, prayer block then advice block.
     * [extra] carries everything else that changes what the user hears without moving an instant — a prayer turned
     * silent, a different recording, the vibration choice — so a run that only changed those is not skipped as
     * "the same plan" inside the guard window.
     */
    fun key(prayer: List<Pair<Int, Long>>, advice: List<Pair<Int, Long>>, extra: String = ""): String =
        prayer.joinToString(",") { "${it.first}@${it.second}" } + "|" +
            advice.joinToString(",") { "${it.first}@${it.second}" } + "|" + extra
}
