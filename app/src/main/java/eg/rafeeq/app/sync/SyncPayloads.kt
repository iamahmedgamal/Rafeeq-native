package eg.rafeeq.app.sync

import eg.rafeeq.app.assistant.AssistantChat
import eg.rafeeq.app.expenses.ExpensesStore
import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.family.FamilyStore
import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.profile.AdhanSounds
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.storage.HomeOrderStore
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultDocuments
import eg.rafeeq.app.worship.ui.WorshipCache

/**
 * The local side of every synced document: how a group is read out of the local stores
 * into a payload string, and how a downloaded payload is written back.
 *
 * Two shapes, on purpose:
 * - Key/value groups (expenses, family, goals, settings) are raw passthrough:
 *   `{"keys": {"<legacy key>": "<stored string>", ...}}`. The stored strings are
 *   copied verbatim, never re-parsed, so a shape the reader does not understand yet
 *   still syncs without loss. A group with nothing stored locally builds to null
 *   (nothing to upload, and nothing for a download to overwrite).
 * - Home order goes through [HomeOrderStore] (the existing interface — `rfq_home_order`
 *   as a list, not a raw string) and the vault through [VaultSync] (ciphertext only).
 *
 * Reads are local-only: the local stores stay the source of truth, and a download is
 * applied only by [apply] under the engine's merge decision — never by a read path.
 */
object SyncPayloads {

    private val EXPENSE_KEYS = setOf(
        ExpensesStore.KEY,
        ExpensesStore.SETTINGS_KEY,
        // Budget limits/categories (LegacyImport KNOWN): part of the expenses group.
        "rfq_monthly_budget_limit",
        "rfq_budget_categories"
    )

    // Medical and growth keys (meds/fevers/growth/labs/vitals/doses/infant) deliberately NOT synced:
    // those features left the app on 12 Dec 2026; existing local data stays dormant on device, never deleted.
    private val FAMILY_KEYS = setOf(
        FamilyStore.KEY_MEMBERS,
        FamilyStore.KEY_SELF_ROLE,
        FamilyStore.KEY_FREE_CHILDREN
    )

    private val SETTINGS_KEYS = setOf(
        // AppSettings: theme mode, colour theme, haptic level.
        "theme",
        "rfq_app_theme",
        "rfq_haptic_level",
        // The notification settings: prayer and adhan choices, the quiet hours, and the per-topic switches.
        // They describe the person, not the device, so they travel. A scheduled alarm does not: that is the
        // device's own business and stays local.
        NotifPrefs.KEY,
        AdhanSounds.ADHAN_CHOICE_KEY
    )

    /** The prayer log and the khatma progress. Both are what the streak is counted from. */
    private val WORSHIP_KEYS = setOf(
        WorshipCache.PRAYER_LOG_KEY,
        WorshipCache.KHATMA_DONE_KEY,
        WorshipCache.KHATMA_DAYS_KEY
    )

    private val TRIPS_KEYS = setOf("rfq_metro_saved")

    /** Which document a local key belongs to, or null when the key is not synced.
     * Used by [SyncingKeyValueStore] to turn a local write into a dirty document. */
    fun docIdForKey(key: String): String? = when {
        key in EXPENSE_KEYS -> SyncDocs.EXPENSES
        key in FAMILY_KEYS -> SyncDocs.FAMILY
        key == GoalsStore.KEY || key.startsWith("rfq_goals") -> SyncDocs.GOALS
        key in SETTINGS_KEYS -> SyncDocs.SETTINGS
        key in WORSHIP_KEYS -> SyncDocs.WORSHIP
        key in TRIPS_KEYS -> SyncDocs.TRIPS
        key == AssistantChat.STORE_KEY -> SyncDocs.CHATS
        key == HomeOrderStore.KEY -> SyncDocs.HOME_ORDER
        key == VaultCrypto.VAULT_META_KEY -> SyncDocs.VAULT
        else -> null
    }

    /** The payload for [docId] from the local stores, or null when the group is empty. */
    fun build(docId: String, store: KeyValueStore, vaultDocs: VaultDocuments?): String? { return when (docId) {
        SyncDocs.VAULT -> {
            val docs = vaultDocs ?: return null
            VaultSync.snapshotPayload(store, docs)?.payload
        }
        SyncDocs.HOME_ORDER -> {
            val order = HomeOrderStore.load(store) ?: return null
            Json.write(linkedMapOf<String, Any?>("order" to order))
        }
        SyncDocs.EXPENSES -> keysPayload(store, EXPENSE_KEYS)
        SyncDocs.FAMILY -> keysPayload(store, FAMILY_KEYS)
        SyncDocs.GOALS -> keysPayload(store, goalsKeys(store))
        SyncDocs.SETTINGS -> keysPayload(store, SETTINGS_KEYS)
        SyncDocs.WORSHIP -> keysPayload(store, WORSHIP_KEYS)
        SyncDocs.TRIPS -> keysPayload(store, TRIPS_KEYS)
        SyncDocs.CHATS -> store.get(AssistantChat.STORE_KEY)?.let { newestChats(it) }
        else -> null
    }
    }

    /**
     * The newest [AssistantChat.MAX_LOCAL_CHATS] conversations, in the stored shape. Both directions go through
     * this: what is uploaded is the same fifteen the screen keeps, and a download cannot bring a longer list back
     * onto a device. A payload that is not a JSON array is null, and the caller treats it as "nothing to send".
     */
    private fun newestChats(text: String?): String? {
        val rows = Json.asArray(Json.parse(text ?: return null)) ?: return null
        val newest = rows.sortedByDescending { row ->
            Json.number(Json.asObject(row)?.get("updatedAt") ?: 0.0) ?: 0.0
        }.take(AssistantChat.MAX_LOCAL_CHATS)
        return Json.write(newest)
    }

    private fun goalsKeys(store: KeyValueStore): Set<String> {
        val keys = LinkedHashSet<String>()
        keys.add(GoalsStore.KEY)
        for (key in store.keys()) if (key.startsWith("rfq_goals")) keys.add(key)
        return keys
    }

    private fun keysPayload(store: KeyValueStore, keys: Set<String>): String? {
        val present = LinkedHashMap<String, Any?>()
        for (key in keys) {
            val value = store.get(key) ?: continue
            present[key] = value
        }
        if (present.isEmpty()) return null
        return Json.write(linkedMapOf<String, Any?>("keys" to present))
    }

    /**
     * Writes a downloaded [payload] into the local stores. Returns false when the
     * payload is not the shape [build] writes — in which case nothing was changed.
     * The caller runs this inside the silenced block, so applying a download never
     * marks the document dirty and never echoes back up.
     */
    fun apply(docId: String, payload: String, store: KeyValueStore, vaultDocs: VaultDocuments?): Boolean { return when (docId) {
        SyncDocs.VAULT -> {
            val docs = vaultDocs ?: return false
            VaultSync.applyPayload(payload, store, docs).ok
        }
        SyncDocs.HOME_ORDER -> {
            val root = Json.asObject(Json.parse(payload)) ?: return false
            val rawOrder = Json.asArray(root["order"]) ?: return false
            val order = rawOrder.mapNotNull { Json.string(it) }
            if (order.size != rawOrder.size) return false
            HomeOrderStore.save(store, order)
            true
        }
        SyncDocs.CHATS -> {
            val trimmed = newestChats(payload) ?: return false
            store.set(AssistantChat.STORE_KEY, trimmed)
            true
        }
        SyncDocs.EXPENSES, SyncDocs.FAMILY, SyncDocs.GOALS, SyncDocs.SETTINGS, SyncDocs.WORSHIP, SyncDocs.TRIPS -> {
            val root = Json.asObject(Json.parse(payload)) ?: return false
            val keys = Json.asObject(root["keys"]) ?: return false
            // Validate everything before writing anything: a half-applied download
            // would leave the group newer in shape but older in content.
            val checked = ArrayList<Pair<String, String>>(keys.size)
            for ((key, value) in keys) {
                val text = Json.string(value) ?: return false
                if (docIdForKey(key) != docId) return false
                checked.add(key to text)
            }
            for ((key, text) in checked) store.set(key, text)
            true
        }
        else -> false
    }
    }
}
