package eg.rafeeq.app.sync

import eg.rafeeq.app.family.FamilyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MedicalResidueSyncTest {
    /**
     * The rule, not the constants: these keys carry a medical record, and none of them may reach a sync
     * document. The app stopped reading and writing all but growth on 12 Dec 2026, so the names are written
     * out here - a key that comes back later has to fail this test.
     */
    @Test fun medicalKeysNoLongerSync() {
        for (key in listOf(
            "rfq_fam_meds", "rfq_fam_fevers", "rfq_fam_labs", "rfq_fam_vitals", "rfq_fam_doses", "rfq_fam_infant"
        )) {
            assertNull("$key must not sync", SyncPayloads.docIdForKey(key))
        }
        assertNull(SyncPayloads.docIdForKey(FamilyStore.KEY_GROWTH))
    }
    @Test fun familyNonMedicalStillSyncs() {
        assertEquals(SyncDocs.FAMILY, SyncPayloads.docIdForKey(FamilyStore.KEY_MEMBERS))
    }
}
