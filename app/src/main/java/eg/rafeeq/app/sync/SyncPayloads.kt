package eg.rafeeq.app.sync

import eg.rafeeq.app.assistant.AssistantChat
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.ExpensesStore
import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.profile.AdhanSounds
import eg.rafeeq.app.profile.NotifPrefsStore
import eg.rafeeq.app.storage.HomeOrderStore
import eg.rafeeq.app.storage.HomeLayoutStore
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultDocuments
import eg.rafeeq.app.worship.ui.WorshipCache

/**
 * The local side of every synced document: how a group is read out of the local stores
 * into a payload string, and how a downloaded payload is written back.
 *
 * Two shapes, on purpose:
 * - Key/value groups (expenses, goals, settings) are raw passthrough:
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
        // Row-deletion tombstones travel with the rows they delete.
        ExpensesLog.EXPENSES_DELETED_KEY,
        // Budget limits/categories (LegacyImport KNOWN): part of the expenses group.
        "rfq_monthly_budget_limit",
        "rfq_budget_categories",
        // The household bills the budget screen asks for, the history it keeps of them, and the transit
        // spend log the transport calculators write into. They are money the person entered, so they travel
        // with the rest of the money; before 20 Dec they stayed on the phone and a new phone lost them.
        "rfq_net_bill",
        "rfq_mob_bill",
        "rfq_household_budget_history",
        "rfq_transit_expense_log",
        "rfq_trip_logs"
    )

    // «بيتك»/family keys are deliberately NOT synced: the section is cancelled in both variants
    // (Ahmed, 2026-12-13) and its code is removed; existing local data stays dormant, never deleted.

    private val SETTINGS_KEYS = setOf(
        HomeLayoutStore.KEY,
        "rfq_planner_v1",
        // AppSettings: theme mode, colour theme, haptic level.
        "theme",
        "rfq_app_theme",
        "rfq_haptic_level",
        // The app's language. The one a person notices immediately on a new phone, and the one that makes
        // every other screen look wrong when it is missing.
        "rfq_lang",
        // The notification settings: prayer and adhan choices, the quiet hours, and the per-topic switches.
        // They describe the person, not the device, so they travel. A scheduled alarm does not: that is the
        // device's own business and stays local.
        NotifPrefsStore.KEY,
        AdhanSounds.ADHAN_CHOICE_KEY,
        // The sealed copy of the vault key (see VaultRecoveryKey): a recovery needs it on the account, and the
        // settings group is the only synced document a phone already reads and writes. It is ciphertext under a
        // KEK the account derives, so what travels is not the key itself. Not the vault's documents - those
        // live in the person's own Drive.
        eg.rafeeq.app.vault.VaultRecoveryFlow.KEY_WRAP,
        // The consent behind that wrap travels with it: without these two, a second phone downloaded the
        // wrap, found no opt-in of its own, and purgeUnconsentedWrap deleted a wrap the person had chosen.
        eg.rafeeq.app.vault.VaultRecoveryFlow.KEY_OPT_IN,
        eg.rafeeq.app.vault.VaultRecoveryFlow.KEY_ON,
        // «ورقك»: which papers a person already has, and the case each service is being done under. They live
        // in the settings group rather than a document of their own because a new document id is a new line in
        // the deployed Firestore rules, and a rules deploy is a change to the owner's account for two keys.
        // `rfq_service_reminders` is deliberately absent: it is the registry of armed alarms and their
        // notification ids, which belong to one phone - a second phone that downloaded it would hold alarms it
        // never set.
        "rfq_svc_have",
        "rfq_svc_checklist_case",
        // The inbox the dashboard writes to, and the ids already seen (so a second phone does not re-badge
        // rows the person has read). Same reason for living here rather than in a document of its own.
        eg.rafeeq.app.inbox.InboxStore.KEY,
        eg.rafeeq.app.inbox.InboxStore.SEEN_KEY,
        // The savings goal (main, 28 Dec 2026): an amount a person typed, not a device setting. It lives in the
        // settings group rather than a document of its own so the deployed Firestore rules do not change.
        eg.rafeeq.app.product.SavingsGoalStore.KEY,
        // The recurring bills a person typed: rent, the internet, the installments. A record they wrote, like the
        // savings goal beside it, so it travels with them to a new phone (main, 29 Dec 2026).
        eg.rafeeq.app.expenses.RecurringExpensesStore.KEY,
        // The person's own choices and records that were only ever on one phone (main, 28 Dec 2026). Every one of
        // them is something a person set or wrote, and losing it on a new phone is losing their work, not a setting
        // the app can pick again: the prayer calculation they follow, the city they pray by, the reciter and tafsir
        // they read, the trains they saved, the recovery question behind the vault, the support
        // conversations they had, and the four flags that keep the first-run tour from starting over.
        "rfq_asr_school",
        "rafeeq_high_latitude_rule",
        "rafeeq_prayer_country",
        "rafeeq_prayer_country_city",
        "rafeeq_prayer_city",
        "rafeeq_prayer_city_mode",
        "rafeeq_reciter",
        "rafeeq_tafsir_ed",
        "rfq_mp3quran_recitation",
        "rfq_train_saved_routes_v1",
        "rfq_train_followed_route_v1",
        eg.rafeeq.app.vault.VaultRecoveryFlow.KEY_QUESTION,
        "rafeeq_support_tickets",
        // The khatma reminder time is deliberately NOT here: it is an alarm, and an alarm is one phone's own
        // appointment. `SyncPayloadsTest.aScheduledAlarmStaysOnTheDevice` guards it.
        "rfq_welcome_seen",
        "tour_done",
        "rfq_perms_done",
        "rfq_home_order_hint_seen"
    )

    /** The prayer log and the khatma progress. Both are what the streak is counted from. */
    private val WORSHIP_KEYS = setOf(
        WorshipCache.PRAYER_LOG_KEY,
        WorshipCache.KHATMA_DONE_KEY,
        WorshipCache.KHATMA_DAYS_KEY,
        // Where the person is in the mushaf and which pages they marked: reading progress, not a device
        // setting. The audio position (`rfq_quran_audio_resume`) is NOT here - it is playback state that
        // belongs to the phone that was playing.
        eg.rafeeq.app.worship.WirdResumeReader.READ_KEY,
        eg.rafeeq.app.worship.WirdResumeReader.PAGE_KEY,
        eg.rafeeq.app.worship.WirdResumeReader.SURAH_KEY,
        eg.rafeeq.app.worship.WirdResumeReader.BOOKMARK_KEY,
        // The person's own name for a bookmark («ورد الفجر» on page 42). Reading progress, like the page it names,
        // and it travels beside the pages rather than inside them (main, 29 Dec 2026).
        eg.rafeeq.app.worship.BookmarkLabelsStore.KEY,
        // The tasbih count and target, and the dhikr counts.
        WorshipCache.TASBEEH_COUNT_KEY,
        WorshipCache.TASBEEH_TARGET_KEY,
        WorshipCache.DHIKR_COUNTS_KEY
    )

    private val TRIPS_KEYS = setOf("rfq_metro_saved")

    /** Which document a local key belongs to, or null when the key is not synced.
     * Used by [SyncingKeyValueStore] to turn a local write into a dirty document. */
    fun docIdForKey(key: String): String? = when {
        key in EXPENSE_KEYS -> SyncDocs.EXPENSES
        key == GoalsStore.KEY || key.startsWith("rfq_goals") -> SyncDocs.GOALS
        key in SETTINGS_KEYS -> SyncDocs.SETTINGS
        key in WORSHIP_KEYS -> SyncDocs.WORSHIP
        key in TRIPS_KEYS -> SyncDocs.TRIPS
        key == AssistantChat.STORE_KEY -> SyncDocs.CHATS
        key == HomeOrderStore.KEY -> SyncDocs.HOME_ORDER
        // The vault's lock and documents are not a sync group any more: they go to the person's Drive.
        key == VaultCrypto.VAULT_META_KEY -> null
        else -> null
    }

    /** The payload for [docId] from the local stores, or null when the group is empty. */
    fun build(docId: String, store: KeyValueStore, vaultDocs: VaultDocuments?): String? { return when (docId) {
        SyncDocs.HOME_ORDER -> {
            val order = HomeOrderStore.load(store) ?: return null
            Json.write(linkedMapOf<String, Any?>("order" to order))
        }
        SyncDocs.EXPENSES -> keysPayload(store, EXPENSE_KEYS)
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
        // Row-deletion tombstones travel with the rows they delete.
        keys.add(GoalsStore.DELETED_KEY)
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
        SyncDocs.EXPENSES, SyncDocs.GOALS, SyncDocs.SETTINGS, SyncDocs.WORSHIP, SyncDocs.TRIPS -> {
            val root = Json.asObject(Json.parse(payload)) ?: return false
            val keys = Json.asObject(root["keys"]) ?: return false
            // Validate everything before writing anything: a half-applied download
            // would leave the group newer in shape but older in content.
            val checked = ArrayList<Pair<String, String>>(keys.size)
            for ((key, value) in keys) {
                val text = Json.string(value) ?: return false
                // A key this build does not know belongs to a newer build. Skipping it keeps the rest of the group
                // syncable on an older phone; refusing the whole payload left that document stuck on FAILED for every
                // pass, with no visible error, until the app was updated (item 5 of the 22 Dec review). The merged
                // payload still carries the unknown keys back up, so nothing is lost from the account.
                if (docIdForKey(key) == docId) checked.add(key to text)
            }
            // A payload that carries keys and none of them belong to this document is not this document's payload:
            // answering true would let the engine mark a download applied that wrote nothing.
            if (checked.isEmpty() && keys.isNotEmpty()) return false
            // Explicit deletion tombstones must delete locally too: without this a
            // key deleted on the other device stayed here and was re-uploaded.
            val deleted = (Json.asObject(root["deletedKeys"])?.keys ?: emptySet()).filter { docIdForKey(it) == docId }
            for (key in deleted) {
                if (checked.any { it.first == key }) return false
            }
            val homeChanged = checked.any { it.first == HomeLayoutStore.KEY && store.get(it.first) != it.second } || HomeLayoutStore.KEY in deleted
            for ((key, text) in checked) store.set(key, text)
            for (key in deleted) store.remove(key)
            if (homeChanged) HomeLayoutStore.changed()
            true
        }
        else -> false
    }
    }
}
