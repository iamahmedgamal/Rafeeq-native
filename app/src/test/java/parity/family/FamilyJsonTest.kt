package parity.family

import eg.rafeeq.app.family.FamilyJson
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The stored shapes must round-trip and must read what the web app wrote. */
class FamilyJsonTest {

    @Test
    fun membersRoundTripThroughTheStoredShape() {
        val members = listOf(
            FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21", vaccines = listOf("v_bcg")),
            FamilyMember("c1", "طفل", "طفل", birthDate = "2026-10-01", vaccines = listOf("v_hbv0", "v_bcg"),
                vacMeta = mapOf("v_bcg" to mapOf("date" to "2026-10-02")))
        )
        val restored = FamilyJson.readMembers(FamilyJson.writeMembers(members))
        assertEquals(members, restored)
    }

    @Test
    fun medsRoundTripThroughTheStoredShape() {
        val meds = listOf(
            FamilyMed("med1", "c1", "قطرة", "2 نقط", hrs = 8, total = 3, taken = 1, startAt = "2026-12-05T09:00:00Z", ongoing = false),
            FamilyMed("med2", "self", "فيتامين", "قرص", hrs = 24, total = 365, ongoing = true, stopped = true)
        )
        val restored = FamilyJson.readMeds(FamilyJson.writeMeds(meds))
        assertEquals(meds, restored)
    }

    @Test
    fun readsALegacyShapedMemberArray() {
        val legacy = """[{"id":"self","name":"أنا","relation":"شخصي","birthDate":"1996-12-21","vaccines":["v_bcg"],"vacMeta":{"v_bcg":{"date":"1997-01-05","note":"مستشفى"}}}]"""
        val members = FamilyJson.readMembers(legacy)
        assertEquals(1, members.size)
        assertEquals("1996-12-21", members.first().birthDate)
        assertEquals("1997-01-05", members.first().vacMeta["v_bcg"]?.get("date"))
        assertEquals("مستشفى", members.first().vacMeta["v_bcg"]?.get("note"))
    }

    @Test
    fun garbageReadsAsEmptyRatherThanThrowing() {
        assertTrue(FamilyJson.readMembers("not json").isEmpty())
        assertTrue(FamilyJson.readMeds(null).isEmpty())
        assertEquals(listOf("a"), FamilyJson.readIds("[\"a\"]"))
        assertTrue(FamilyJson.readBool("nonsense", true))
    }
}
