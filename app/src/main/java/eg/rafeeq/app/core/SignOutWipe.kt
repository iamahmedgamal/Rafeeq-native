package eg.rafeeq.app.core

/**
 * Whether signing out may delete what this phone holds.
 *
 * The wipe is the last step of leaving an account, and the account's copy stops being reachable at the same moment.
 * Two things therefore have to be true before it runs: the session really closed ([closed]), and there is no signed-in
 * identity left ([uidAfter]). A close that failed keeps the local copy — a phone that could not reach the account is
 * the one case where the phone's own data is the only copy left.
 *
 * Extracted from the sign-out button so the rule can be tested without a screen: the button used to read
 * `if (closed && au == null)` inline, where no test could reach it.
 */
object SignOutWipe {
    fun wipesAfterClose(closed: Boolean, uidAfter: String?): Boolean = closed && uidAfter == null
}
