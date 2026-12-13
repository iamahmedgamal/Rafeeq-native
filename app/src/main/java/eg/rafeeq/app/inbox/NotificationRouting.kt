package eg.rafeeq.app.inbox

/**
 * Notification tap destination, resolved in one place.
 *
 * Defect fixed: community notifications arrived with postId but no
 * targetTab, so a tap had a post to open and no tab to open it in.
 * Rule: a postId (or a community origin) implies the community tab
 * when targetTab is absent. An explicit targetTab always wins.
 * Nothing is invented beyond that implication: no postId and no
 * targetTab and no community origin = not actionable.
 */
object NotificationRouting {

    const val COMMUNITY_TAB = "community"

    sealed interface Destination {
        data class Post(val tab: String, val postId: String, val commentId: String?) : Destination
        data class Tab(val tab: String) : Destination
        data object None : Destination
    }

    /** Effective tab: explicit targetTab, else community when the row points at a post/community. */
    fun effectiveTargetTab(m: InboxMsg): String = when {
        m.targetTab.isNotBlank() -> m.targetTab
        m.postId.isNotBlank() -> COMMUNITY_TAB
        m.from.startsWith(COMMUNITY_TAB) -> COMMUNITY_TAB
        else -> ""
    }

    fun destination(m: InboxMsg): Destination {
        val tab = effectiveTargetTab(m)
        return when {
            m.postId.isNotBlank() && tab.isNotEmpty() ->
                Destination.Post(tab, m.postId, m.commentId.takeIf { it.isNotBlank() })
            tab.isNotEmpty() -> Destination.Tab(tab)
            else -> Destination.None
        }
    }

    /** Normalise on ingest so stored rows carry the tab too, not only the tap handler. */
    fun normalised(m: InboxMsg): InboxMsg =
        if (m.targetTab.isBlank()) m.copy(targetTab = effectiveTargetTab(m)) else m
}
