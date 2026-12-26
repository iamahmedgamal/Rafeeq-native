package eg.rafeeq.app.sync

/**
 * Whether signing out may go ahead, given the pass that ran first.
 *
 * Signing out deletes everything this phone holds, and the account's copy stops being reachable at the same moment. A
 * pass that did not write its documents therefore takes the only copy with it, so the decision is a gate rather than a
 * detail inside the button.
 *
 * It never refuses: a person who wants to leave an account may leave, even when the account is unreachable. It says what
 * will be lost and lets them decide.
 *
 * - null report, any FAILED or SKIPPED_TOO_LARGE: something on this phone may not be on the account. Warn.
 * - UNAVAILABLE on a configured backend: an identity was lost or could not be checked. Warn.
 * - all UNAVAILABLE on an explicitly unconfigured backend: there is no sync lane; proceed.
 */
object SignOutGate {
    /** Go ahead, or say what will be lost and let the person decide. Never "you may not". */
    enum class Answer { PROCEED, WARN }

    fun answer(report: SyncReport?): Answer {
        if (report == null) return Answer.WARN
        val outcomes = report.outcomes.values
        if (outcomes.isEmpty()) return Answer.WARN
        if (outcomes.any { it == SyncAction.FAILED || it == SyncAction.SKIPPED_TOO_LARGE }) return Answer.WARN
        val unavailable = outcomes.count { it == SyncAction.UNAVAILABLE }
        if (unavailable == 0 || (unavailable == outcomes.size && !report.syncConfigured)) return Answer.PROCEED
        return Answer.WARN
    }
}
