package eg.rafeeq.app.family.ui

/**
 * The first-aid section's only outside dependency. The legacy card has a call button for the emergency
 * number (Family.jsx:698); a phone call needs a platform intent, which this tree does not wire, so the
 * shipped default reports itself unavailable and the card shows the number as plain text instead of a
 * button that would do nothing when tapped.
 */
interface FamilyDialer {
    fun available(): Boolean
    suspend fun dial(number: String): Boolean
}

object NoFamilyDialer : FamilyDialer {
    override fun available(): Boolean = false
    override suspend fun dial(number: String): Boolean = false
}
