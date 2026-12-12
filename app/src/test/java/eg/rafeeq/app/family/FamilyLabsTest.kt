package eg.rafeeq.app.family

import eg.rafeeq.app.family.ui.FamilyUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The lab-center autocomplete, ported from Family.jsx: knownLabs (line 185) is every recorded center.
 * The photo downscale that used to live here went with LabPhoto on 12 Dec 2026.
 */
class FamilyLabsTest {

    @Test fun knownLabsIsEveryRecordedCenterAcrossMembers() {
        val ui = FamilyUi(
            members = listOf(FamilyMember("self", "أنا", "شخصي"), FamilyMember("c1", "يوسف", "طفل")),
            selId = "c1",
            labs = listOf(
                LabEntry("l1", "self", name = "CBC", value = "7", center = "معمل النيل"),
                LabEntry("l2", "c1", name = "Hb", value = "9.2", center = "معمل المختبر"),
                // The same center twice must collapse, and a blank center must not become a suggestion.
                LabEntry("l3", "c1", name = "CRP", value = "3", center = "معمل النيل"),
                LabEntry("l4", "c1", name = "Vit D", value = "18", center = "  ")
            )
        )
        assertEquals(listOf("معمل النيل", "معمل المختبر"), ui.knownLabs)
        assertFalse(ui.knownLabs.any { it.isBlank() })
    }

    @Test fun knownLabsIsEmptyBeforeAnythingIsRecorded() {
        val ui = FamilyUi(members = listOf(FamilyMember("self", "أنا", "شخصي")), selId = "self")
        assertTrue(ui.knownLabs.isEmpty())
    }

    @Test fun aSavedPhotoReachesTheRecord() {
        val ui = FamilyUi(members = listOf(FamilyMember("self", "أنا", "شخصي")), selId = "self")
        val url = "data:image/jpeg;base64,AAAA"
        val next = ui.addLab("Hb", "9.2", "11", "14", "2026-12-04", "معمل النيل", "", url, "lb1")
        assertEquals(url, next.labs.first().photo)
        // And the center it recorded is now a suggestion for the next entry.
        assertEquals(listOf("معمل النيل"), next.knownLabs)
    }

    @Test fun thePhotoBudgetIsSpentAcrossTheWholeList() {
        // A measured 520px report photo is about 55 thousand characters as a data URL.
        val photo = "data:image/jpeg;base64," + "A".repeat(55_000)
        val one = LabEntry("l1", "c1", name = "Hb", value = "9", photo = photo)
        assertEquals(photo.length, FamilyRecords.photoChars(listOf(one)))
        assertTrue(FamilyRecords.canAttachPhoto(listOf(one), photo))
        // Thirteen fit, and the fourteenth is refused rather than dropped quietly.
        val thirteen = (1..13).map { LabEntry("l$it", "c1", name = "Hb", value = "9", photo = photo) }
        assertTrue(FamilyRecords.canAttachPhoto(thirteen, photo))
        assertFalse(FamilyRecords.canAttachPhoto(thirteen + LabEntry("l14", "c1", name = "Hb", value = "9", photo = photo), photo))
    }

    @Test fun aRecordWithoutAPhotoCostsNothing() {
        val plain = LabEntry("l1", "c1", name = "Hb", value = "9")
        assertEquals(0, FamilyRecords.photoChars(listOf(plain)))
        assertTrue(FamilyRecords.canAttachPhoto(listOf(plain), "x".repeat(FamilyRecords.PHOTO_BUDGET_CHARS)))
    }
}
