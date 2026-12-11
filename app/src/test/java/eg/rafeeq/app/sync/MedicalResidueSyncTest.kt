package eg.rafeeq.app.sync

import eg.rafeeq.app.family.FamilyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MedicalResidueSyncTest {
    @Test fun medicalKeysNoLongerSync() {
        assertNull(SyncPayloads.docIdForKey(FamilyStore.KEY_MEDS))
        assertNull(SyncPayloads.docIdForKey(FamilyStore.KEY_FEVERS))
        assertNull(SyncPayloads.docIdForKey(FamilyStore.KEY_GROWTH))
        assertNull(SyncPayloads.docIdForKey(FamilyStore.KEY_LABS))
        assertNull(SyncPayloads.docIdForKey(FamilyStore.KEY_VITALS))
        assertNull(SyncPayloads.docIdForKey(FamilyStore.KEY_DOSES))
        assertNull(SyncPayloads.docIdForKey(FamilyStore.KEY_INFANT))
    }
    @Test fun familyNonMedicalStillSyncs() {
        assertEquals(SyncDocs.FAMILY, SyncPayloads.docIdForKey(FamilyStore.KEY_MEMBERS))
    }
}
