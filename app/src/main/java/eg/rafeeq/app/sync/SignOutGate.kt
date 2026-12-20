package eg.rafeeq.app.sync

/**
 * Whether signing out may go ahead, given the pass that ran first.
 *
 * Signing out deletes everything this phone holds, and the account's copy stops being reachable at the same moment. A
 * pass that did not write its documents therefore takes the only copy with it, so the decision is a gate rather than a
 * detail inside the button.
 *
 * - null report: the pass threw. Not safe.
 * - any FAILED: a document that is on the phone and not on the account. Not safe.
 * - every UNAVAILABLE: there is no sync lane at all (a build with no Firebase config), so there is nothing to wait for
 *   and refusing would trap the person.
 * - some UNAVAILABLE: the pass lost its identity half way. Not safe.
 */
object SignOutGate {
    fun allowed(report: SyncReport?): Boolean {
        if (report == null) return false
        val outcomes = report.outcomes.values
        if (outcomes.isEmpty()) return false
        if (outcomes.any { it == SyncAction.FAILED }) return false
        val unavailable = outcomes.count { it == SyncAction.UNAVAILABLE }
        if (unavailable == 0) return true
        return unavailable == outcomes.size
    }
}
