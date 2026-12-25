package eg.rafeeq.app.community

import eg.rafeeq.app.core.AuthUser

/**
 * Who may act as Rafeeq's official account, or moderate other people's content (main, 23 Dec).
 *
 * One list, in one place: adding a moderator later is one line here plus the same line in `firestore.rules`, not a
 * new rule in five screens. **This flag draws the interface only** - the identity choice in the composer, the badge,
 * the delete buttons. What actually protects the data is `firestore.rules`: it refuses an `official` field, or the
 * deletion of someone else's comment, from anyone whose verified address is not on its own copy of this list. A
 * client check can always be bypassed by a client that does not run this code.
 *
 * The address must be **verified by the provider**. An unverified one is a string somebody typed into a fresh
 * account, so trusting it would hand the official badge to anyone who signs up with the right text.
 */
object CommunityAdmin {
    /** The addresses that carry the official account and the moderation tools. Lowercase; compared lowercase. */
    val emails: Set<String> = setOf(
        "ahmedgamalhq@gmail.com",
    )

    /** True when this account may use the official identity and the moderation tools. */
    fun isAdmin(user: AuthUser?): Boolean {
        // Locale.ROOT, not the device default (Gemini review, 24 Dec): in a Turkish locale «GMAIL» lowercases to
        // «gmaıl» and the admin would lose the official identity and the moderation tools on their own phone.
        val email = user?.email?.trim()?.lowercase(java.util.Locale.ROOT) ?: return false
        return user.emailVerified && email in emails
    }
}
