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
 * - null report or any FAILED: something on this phone is not on the account. Warn.
 * - every UNAVAILABLE: there is no sync lane at all (a build with no Firebase config). Nothing to lose: proceed.
 * - some UNAVAILABLE: the pass lost its identity half way. Warn.
 */
object SignOutGate {
    /** Go ahead, or say what will be lost and let the person decide. Never "you may not". */
    enum class Answer { PROCEED, WARN }

    fun answer(report: SyncReport?): Answer {
        if (report == null) return Answer.WARN
        val outcomes = report.outcomes.values
        if (outcomes.isEmpty()) return Answer.WARN
        if (outcomes.any { it == SyncAction.FAILED }) return Answer.WARN
        val unavailable = outcomes.count { it == SyncAction.UNAVAILABLE }
        // Every document unavailable: there is no sync lane in this build, so there is nothing to lose and nothing to
        // wait for. Some of them: the pass lost its identity half way, which is worth a warning.
        if (unavailable == 0 || unavailable == outcomes.size) return Answer.PROCEED
        return Answer.WARN
    }
}
