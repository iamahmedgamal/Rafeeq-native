package eg.rafeeq.app.family

import eg.rafeeq.app.storage.KeyValueStore

/**
 * The legacy localStorage keys, read and written through FamilyJson in the same shapes the web app
 * used, so an imported profile opens here without migration.
 */
object FamilyStore {
    const val KEY_MEMBERS = "rfq_fam_members"
    const val KEY_MEDS = "rfq_fam_meds"
    const val KEY_FEVERS = "rfq_fam_fevers"
    const val KEY_GROWTH = "rfq_fam_growth"
    const val KEY_LABS = "rfq_fam_labs"
    const val KEY_VITALS = "rfq_fam_vitals"

    /** Not a legacy key: the device-side dose log the household block now keeps locally. */
    const val KEY_DOSES = "rfq_fam_doses"
    const val KEY_SELF_ROLE = "rfq_fam_self_role"
    const val KEY_FREE_CHILDREN = "rfq_free_children"

    fun readMembers(store: KeyValueStore): List<FamilyMember> = FamilyJson.readMembers(store.get(KEY_MEMBERS))
    fun writeMembers(store: KeyValueStore, members: List<FamilyMember>) =
        store.set(KEY_MEMBERS, FamilyJson.writeMembers(members))

    fun readMeds(store: KeyValueStore): List<FamilyMed> = FamilyJson.readMeds(store.get(KEY_MEDS))
    fun writeMeds(store: KeyValueStore, meds: List<FamilyMed>) = store.set(KEY_MEDS, FamilyJson.writeMeds(meds))

    fun readFevers(store: KeyValueStore): List<FeverEntry> = FamilyJson.readFevers(store.get(KEY_FEVERS))
    fun writeFevers(store: KeyValueStore, fevers: List<FeverEntry>) = store.set(KEY_FEVERS, FamilyJson.writeFevers(fevers))

    fun readGrowth(store: KeyValueStore): List<GrowthEntry> = FamilyJson.readGrowth(store.get(KEY_GROWTH))
    fun writeGrowth(store: KeyValueStore, entries: List<GrowthEntry>) = store.set(KEY_GROWTH, FamilyJson.writeGrowth(entries))

    fun readLabs(store: KeyValueStore): List<LabEntry> = FamilyJson.readLabs(store.get(KEY_LABS))
    fun writeLabs(store: KeyValueStore, entries: List<LabEntry>) = store.set(KEY_LABS, FamilyJson.writeLabs(entries))

    /** InfantTracker.jsx keeps its own key, so this one matches legacy exactly. */
    const val KEY_INFANT = InfantLog.KEY

    fun readInfant(store: KeyValueStore): List<InfantEntry> = FamilyJson.readInfant(store.get(KEY_INFANT))
    fun writeInfant(store: KeyValueStore, entries: List<InfantEntry>) = store.set(KEY_INFANT, FamilyJson.writeInfant(entries))

    fun readVitals(store: KeyValueStore): List<VitalReading> = FamilyJson.readVitals(store.get(KEY_VITALS))
    fun writeVitals(store: KeyValueStore, entries: List<VitalReading>) = store.set(KEY_VITALS, FamilyJson.writeVitals(entries))

    fun readDoses(store: KeyValueStore): List<DoseEntry> = FamilyJson.readDoses(store.get(KEY_DOSES))
    fun writeDoses(store: KeyValueStore, entries: List<DoseEntry>) = store.set(KEY_DOSES, FamilyJson.writeDoses(entries))

    fun readIds(store: KeyValueStore, key: String): List<String> = FamilyJson.readIds(store.get(key))
    fun writeIds(store: KeyValueStore, key: String, ids: List<String>) = store.set(key, FamilyJson.writeIds(ids))

    fun readBool(store: KeyValueStore, key: String, fallback: Boolean): Boolean =
        FamilyJson.readBool(store.get(key), fallback)
}
