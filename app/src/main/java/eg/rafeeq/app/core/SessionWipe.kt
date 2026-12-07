package eg.rafeeq.app.core

import eg.rafeeq.app.notif.ScheduleState
import eg.rafeeq.app.profile.NotifPrefsStore
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.tutorial.PermsGate
import eg.rafeeq.app.tutorial.TourData

/**
 * What leaving the account does to this device, and what it must not touch.
 *
 * The bug this exists for: signing out used to clear nothing at all, so on a phone two people use the next person
 * signed in and inherited the previous one's assistant conversations, support tickets, family records, expenses, goals
 * and budget. Nothing said so, and it happened by accident rather than by choice.
 *
 * Two different actions, because they have different consequences:
 *  - [signOut] ends a session. It clears everything the session wrote and keeps the vault: the documents are sealed
 *    with a PIN only their owner knows and are unrecoverable if the meta goes, so an accidental sign-out must never
 *    destroy them. It also keeps the device's own flags, which are not account data.
 *  - [everything] is the person saying «امسح كل حاجة على الجهاز ده». It clears the vault as well, and the screen that
 *    offers it must say plainly that the documents will be gone and cannot be recovered.
 *
 * The keep-list is a prefix and a short set, so a key added later is cleared by default: a new piece of session data
 * that nobody remembered to list still goes, which is the failure mode worth defaulting to. [KEEP_PREFIXES] is the one
 * place a vault key has to be recognised, and it is a prefix rather than a list for the same reason.
 */
object SessionWipe {

    /** Vault keys, by prefix, so a new one cannot be wiped by being forgotten here. */
    private val KEEP_PREFIXES = listOf("rfq_vault")

    /**
     * Device flags, not account data: the next person keeps their notification setup and is not walked through
     * onboarding again.
     *
     * Every entry is the constant its owner declares, never a copy of the string. A copy compiles and works until
     * someone renames the key, and then this list keeps a name nothing writes while the real flag is cleared on the
     * way past, so the next person is walked through the permission gate and the tour again with no sign why.
     */
    private val KEEP_EXACT: Set<String> = setOf(
        NotifPrefsStore.KEY,
        NotifPrefsStore.REMOTE_AUDIO_KEY,
        NotifPrefsStore.MIGRATION_KEY,
        ScheduleState.KEY,
        PermsGate.KEY,
        TourData.KEY,
    )

    fun keeps(key: String): Boolean = KEEP_EXACT.contains(key) || KEEP_PREFIXES.any { key.startsWith(it) }

    /** Ends a session. Returns how many keys went, so the caller can say what happened rather than assume it. */
    fun signOut(store: KeyValueStore): Int = clear(store) { keeps(it) }

    /** The explicit device wipe: everything, the vault included. */
    fun everything(store: KeyValueStore): Int = clear(store) { false }

    private fun clear(store: KeyValueStore, keep: (String) -> Boolean): Int {
        var removed = 0
        for (key in store.keys()) {
            if (keep(key)) continue
            store.remove(key)
            removed++
        }
        return removed
    }
}
