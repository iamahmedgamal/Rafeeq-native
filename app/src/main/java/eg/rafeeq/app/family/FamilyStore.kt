package eg.rafeeq.app.family

import eg.rafeeq.app.storage.KeyValueStore

/**
 * The legacy localStorage keys, read and written through FamilyJson in the same shapes the web app
 * used, so an imported profile opens here without migration.
 *
 * What is left is what the tab still shows: the household and its growth records. The medication, fever,
 * lab, vitals, dose and infant keys are not read, written or synced any more (12 Dec 2026). A key that a
 * user's device already holds stays where it is: this app stopped touching it, it did not delete it.
 */
object FamilyStore {
    const val KEY_MEMBERS = "rfq_fam_members"
    const val KEY_GROWTH = "rfq_fam_growth"
    const val KEY_SELF_ROLE = "rfq_fam_self_role"
    const val KEY_FREE_CHILDREN = "rfq_free_children"

    /** The screen's own reminder preferences, not a medical schedule. */
    const val KEY_REM_ON = "rfq_rem_on"
    const val KEY_REM_NAMES = "rfq_rem_names"

    fun readMembers(store: KeyValueStore): List<FamilyMember> = FamilyJson.readMembers(store.get(KEY_MEMBERS))
    fun writeMembers(store: KeyValueStore, members: List<FamilyMember>) =
        store.set(KEY_MEMBERS, FamilyJson.writeMembers(members))

    fun readGrowth(store: KeyValueStore): List<GrowthEntry> = FamilyJson.readGrowth(store.get(KEY_GROWTH))
    fun writeGrowth(store: KeyValueStore, entries: List<GrowthEntry>) = store.set(KEY_GROWTH, FamilyJson.writeGrowth(entries))

    fun readIds(store: KeyValueStore, key: String): List<String> = FamilyJson.readIds(store.get(key))
    fun writeIds(store: KeyValueStore, key: String, ids: List<String>) = store.set(key, FamilyJson.writeIds(ids))

    fun readBool(store: KeyValueStore, key: String, fallback: Boolean): Boolean =
        FamilyJson.readBool(store.get(key), fallback)
}
