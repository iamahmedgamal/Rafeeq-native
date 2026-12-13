package parity.family

import eg.rafeeq.app.family.FamilyJson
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
    fun readsALegacyShapedMemberArray() {
        val legacy = """[{"id":"self","name":"أنا","relation":"شخصي","birthDate":"1996-12-21","vaccines":["v_bcg"],"vacMeta":{"v_bcg":{"date":"1997-01-05","note":"مستشفى"}}}]"""
        val members = FamilyJson.readMembers(legacy)
        assertEquals(1, members.size)
        assertEquals("1996-12-21", members.first().birthDate)
        // The per-vaccine dates are not shown anywhere any more, but a stored record is carried through
        // unchanged: nothing a device holds is dropped on the way.
        assertEquals(listOf("v_bcg"), members.first().vaccines)
        assertEquals("1997-01-05", members.first().vacMeta["v_bcg"]?.get("date"))
        assertEquals("مستشفى", members.first().vacMeta["v_bcg"]?.get("note"))
    }

}
