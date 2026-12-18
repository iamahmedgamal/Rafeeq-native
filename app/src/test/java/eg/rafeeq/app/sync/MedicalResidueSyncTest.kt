package eg.rafeeq.app.sync

import org.junit.Assert.assertNull
import org.junit.Test

class MedicalResidueSyncTest {
    /**
     * The rule, not the constants: these keys carry a medical record or a growth measurement, and none of them
     * may reach a sync document. The app stopped reading and writing them on 12 Dec 2026, so the names are
     * written out here - a key that comes back later has to fail this test.
     */
    @Test fun medicalKeysNoLongerSync() {
        for (key in listOf(
            "rfq_fam_meds", "rfq_fam_fevers", "rfq_fam_labs", "rfq_fam_vitals", "rfq_fam_doses", "rfq_fam_infant",
            "rfq_fam_growth"
        )) {
            assertNull("$key must not sync", SyncPayloads.docIdForKey(key))
        }
    }
    @Test fun familyKeysNoLongerSync() {
        // «بيتك» is cancelled in both variants (Ahmed, 2026-12-13): the members/role keys left
        // with the section, so none of them may reach a sync document either.
        for (key in listOf("rfq_fam_members", "rfq_fam_self_role", "rfq_free_children")) {
            assertNull("$key must not sync", SyncPayloads.docIdForKey(key))
        }
    }
}
