package eg.rafeeq.app.core

/**
 * Whether the signed-in member is entitled to pro features.
 *
 * Two booleans on purpose: [resolved] says a source has answered at least once, [pro] says the answer was yes. An
 * unresolved check counts as not pro, so a screen can tell "not checked yet" from "checked, not pro" and hold its
 * pro-only controls back until [resolved] is true. The app resolves this at start, before the expenses card paints.
 */
interface Entitlements {
    val resolved: Boolean
    val pro: Boolean

    /** Ask the source again and return the new answer. */
    suspend fun refresh(): Boolean
}

/** No entitlement source wired yet: resolved with a false answer, which is the same as a checked non-subscriber. */
object NoEntitlements : Entitlements {
    override val resolved: Boolean = true
    override val pro: Boolean = false
    override suspend fun refresh(): Boolean = false
}
